package xyz.giuseppem99.dettato;

import android.content.Context;
import java.io.*;
import java.util.zip.GZIPInputStream;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Collega l'app a TinyASR: carica il modello e trasforma l'audio in testo. */
final class Engine {
    static { System.loadLibrary("dettato"); }
    // Realizzati in native/bridge.c. I long sono puntatori nativi, 0 indica un errore.
    private static native long load(String path, String vad);
    private static native void unload(long model);
    private static native long begin(long model);
    private static native byte[] events(long session, short[] samples, int count);
    private static native boolean speech(long session);
    private static native void end(long file);

    // Usato solo dal thread worker della tastiera, quindi senza lock.
    private long model;
    private static void expand(Context c, String name, File target) throws IOException {
        try (InputStream in = new GZIPInputStream(c.getAssets().open(name));
             OutputStream out = new FileOutputStream(target)) {
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        }
    }

    // TinyASR apre i modelli da un percorso, ma nell'APK sono compressi: si estraggono in due
    // file temporanei, eliminati subito dopo il caricamento. Su disco vanno solo i modelli
    // pubblici, mai l'audio o il testo.
    private void prepare(Context c) throws IOException {
        File a = File.createTempFile("asr", ".tzf", c.getCacheDir());
        File b = File.createTempFile("vad", ".onnx", c.getCacheDir());
        try {
            expand(c, "model.bin", a);
            expand(c, "vad.bin", b);
            model = load(a.getPath(), b.getPath());
            if (model == 0) throw new IOException();
        } finally {
            a.delete();
            b.delete();
        }
    }

    Stream open(Context c) throws IOException {
        if (model == 0) prepare(c);
        long handle = begin(model);
        if (handle == 0) throw new IOException();
        return new Stream(handle);
    }

    /** Una singola dettatura. Va sempre chiusa, perché occupa memoria nativa. */
    static final class Stream implements AutoCloseable {
        private final long handle;
        // stable: parole ormai definitive. partial: bozza che può ancora cambiare.
        private final StringBuilder stable = new StringBuilder();
        private String partial = "";
        private int quietSamples;
        private boolean heard;

        Stream(long handle) { this.handle = handle; }

        private static void append(StringBuilder out, JSONArray words) throws JSONException {
            for (int i=0; i<words.length(); i++) {
                JSONObject word = words.getJSONObject(i);
                // "join" indica un pezzo da unire alla parola precedente, senza spazio.
                if (out.length()>0 && !word.optBoolean("join")) out.append(' ');
                out.append(word.getString("text"));
            }
        }

        private boolean apply(byte[] data) throws IOException, JSONException {
            if (data == null) throw new IOException();
            // Due byte sono "[]": nessuna novità. È il caso più frequente, si evita di leggere il JSON.
            if (data.length == 2) return false;
            JSONArray batch = new JSONArray(new String(data, StandardCharsets.UTF_8));
            boolean changed = false;
            for (int i=0; i<batch.length(); i++) {
                JSONObject event = batch.getJSONObject(i);
                String type = event.getString("type");
                switch (type) {
                    // La bozza nuova sostituisce la precedente.
                    case "partial":
                        StringBuilder draft = new StringBuilder();
                        append(draft,event.getJSONArray("open"));
                        append(draft,event.getJSONArray("tail"));
                        partial = draft.toString();
                        changed = true;
                        break;
                    // "commit" aggiunge parole definitive, "replace" riscrive tutta la trascrizione.
                    case "commit":
                    case "replace":
                        if (type.equals("replace")) stable.setLength(0);
                        append(stable,event.getJSONArray("words"));
                        partial = "";
                        changed = true;
                        break;
                    // Gli altri eventi si ignorano: la fine di una frase non termina la dettatura.
                }
            }
            return changed;
        }

        boolean push(short[] frame, int n) throws IOException, JSONException {
            boolean changed = apply(events(handle, frame, n));
            if (speech(handle)) {
                quietSamples = 0;
                heard = true;
            } else quietSamples += n;
            return changed;
        }

        // Stop automatico dopo 5 secondi di silenzio, 10 se non si è ancora parlato,
        // per lasciare il tempo di iniziare.
        int secondsLeft() {
            return (heard ? 5 : 10) - quietSamples / 16000;
        }

        String preview() {
            // Bastano gli ultimi 400 caratteri: il riquadro ne mostra pochi e così resta veloce
            // anche nelle dettature lunghe. Non si taglia a metà un carattere doppio.
            int from = Math.max(0,stable.length()-400);
            if (from > 0 && Character.isLowSurrogate(stable.charAt(from))) from++;
            return (stable.substring(from) + " " + partial).trim();
        }

        String finish() throws IOException, JSONException {
            apply(events(handle,null,0));
            // A capo e caratteri di controllo diventano spazi, perché in alcuni campi
            // potrebbero avere effetti imprevisti.
            return stable.toString().replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]+", " ").trim();
        }

        @Override public void close() { end(handle); }
    }

    void close() {
        if (model != 0) unload(model);
        model = 0;
    }
}
