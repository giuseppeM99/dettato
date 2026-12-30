package xyz.giuseppem99.dettato;

import android.inputmethodservice.InputMethodService;
import android.media.*;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.util.Arrays;
import java.util.concurrent.*;
import static android.Manifest.permission.RECORD_AUDIO;

/**
 * Tastiera di sola dettatura. Si avvia da sola quando compare, inserisce il testo
 * confermato e torna alla tastiera usata prima.
 */
public final class VoiceIme extends InputMethodService {
    private static final int RATE = 16000;
    // Due thread separati: il microfono continua a registrare anche mentre il modello
    // si carica o resta indietro, così non si perdono le prime parole.
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ExecutorService recorder = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());
    private Engine engine;
    private TextView status, preview;
    private LevelView level;
    private Button confirm;
    private boolean visible, leaving, autoStart;
    private Session active;
    // Cursore del campo, comunicato da Android. Sono solo posizioni: il testo non viene letto.
    private int selStart = -1, selEnd = -1;
    // Dettatura inserita che aspetta di essere inviata, e dove deve trovarsi il cursore.
    private Session sending;
    private int sendAt;
    private final Runnable leave = () -> {
        sending = null;
        if (!visible || leaving) return;
        idle(R.string.ime_inserted);
        previous();
    };

    // Una dettatura. È legata al campo in cui è iniziata: se il campo cambia, il testo
    // viene scartato invece di finire in quello sbagliato.
    private static final class Session {
        final InputConnection connection;
        // Fino a 10 secondi di audio in attesa del modello (250 blocchi da 40 ms).
        // Resta in memoria, non viene mai scritto su disco.
        final BlockingQueue<short[]> frames = new ArrayBlockingQueue<>(250);
        // stop: chiude e trascrive quanto detto. cancelled: butta via tutto.
        volatile boolean stop, cancelled, captureDone, failed;
        // Android sta dando il microfono a un'altra app e a noi solo silenzio.
        volatile boolean silenced;
        // Azione chiesta tenendo premuto Conferma, da eseguire una volta dopo l'inserimento.
        int action = EditorInfo.IME_ACTION_NONE;
        Session(InputConnection c) { connection = c; }
    }

    private boolean locked() {
        return !getSystemService(PowerManager.class).isInteractive()
            || getSystemService(android.app.KeyguardManager.class).isKeyguardLocked();
    }

    // Nessun tipo di campo è escluso, nemmeno le password: decide chi usa la tastiera.
    // A schermo bloccato invece non si registra mai.
    private boolean allowed() {
        return !locked() && getCurrentInputEditorInfo() != null
            && getCurrentInputStarted() && getCurrentInputConnection() != null;
    }

    // Da controllare prima di ogni effetto visibile: i risultati arrivano da altri thread,
    // quando la tastiera può essere già chiusa o su un altro campo.
    private boolean current(Session s) {
        return visible && !leaving && s == active && !s.cancelled && isInputViewShown() && allowed()
            && getCurrentInputConnection() == s.connection;
    }

    // Cosa fare dopo l'inserimento se si tiene premuto Conferma. Si usa l'azione dichiarata dal
    // campo (invia, vai, cerca). I campi a più righe di solito non la dichiarano, ma molte chat,
    // come Telegram, inviano lo stesso se la ricevono. Alle altre arriva un Invio che i campi
    // standard scartano, senza andare a capo. Chi dichiara "nessuna azione", come le pagine web
    // con campi a più righe, riceve solo il testo.
    private int sendAction() {
        EditorInfo field = getCurrentInputEditorInfo();
        int action = field.imeOptions & EditorInfo.IME_MASK_ACTION;
        if (action == EditorInfo.IME_ACTION_SEND || action == EditorInfo.IME_ACTION_GO
            || action == EditorInfo.IME_ACTION_SEARCH) return action;
        boolean multiline = (field.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT
            && (field.inputType & InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0;
        return multiline && action != EditorInfo.IME_ACTION_NONE ? EditorInfo.IME_ACTION_SEND
            : EditorInfo.IME_ACTION_NONE;
    }

    @Override public View onCreateInputView() {
        abort();
        View panel = getLayoutInflater().inflate(R.layout.ime, null);
        int p = (int)(12 * getResources().getDisplayMetrics().density);
        // Da Android 15 la finestra arriva sotto la barra di navigazione. Lo spazio per la barra
        // a tre pulsanti è riservato subito, così il pannello non salta quando arrivano le misure.
        int bottom = Build.VERSION.SDK_INT >= 35 ? 4*p : 0;
        panel.setPadding(p,p,p,p+bottom);
        panel.setOnApplyWindowInsetsListener((view, insets) -> {
            WindowInsets root = view.getRootWindowInsets();
            if (Build.VERSION.SDK_INT >= 30 && root != null) {
                android.graphics.Insets bars = root.getInsets(WindowInsets.Type.navigationBars());
                view.setPadding(p+bars.left, p, p+bars.right, p+Math.max(bottom, bars.bottom));
            }
            return insets;
        });
        status = panel.findViewById(R.id.status);
        preview = panel.findViewById(R.id.preview);
        preview.setMovementMethod(android.text.method.ScrollingMovementMethod.getInstance());
        level = panel.findViewById(R.id.level);
        confirm = panel.findViewById(R.id.confirm);
        confirm.setOnClickListener(v -> stop());
        confirm.setOnLongClickListener(v -> {
            if (active != null && current(active)) active.action = sendAction();
            stop();
            return true;
        });
        panel.findViewById(R.id.cancel).setOnClickListener(v -> {
            abort();
            idle(R.string.ime_cancelled);
            previous();
        });
        matchNavigationBar();
        idle(R.string.ime_ready);
        return panel;
    }

    // Fino ad Android 14 la barra ha un colore proprio; le icone seguono sempre il tema.
    @SuppressWarnings("deprecation")
    private void matchNavigationBar() {
        Window window = getWindow().getWindow();
        if (window == null) return;
        window.setNavigationBarColor(getColor(R.color.background));
        View decor = window.getDecorView();
        int flags = decor.getSystemUiVisibility(), light = View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        decor.setSystemUiVisibility(getResources().getBoolean(R.bool.light) ? flags | light : flags & ~light);
    }

    // In orizzontale Android coprirebbe l'app con un editor a tutto schermo: qui non serve.
    @Override public boolean onEvaluateFullscreenMode() { return false; }

    private void idle(int message) {
        if (confirm == null) return;
        preview.setText("");
        preview.setHint(null);
        level.clear();
        if (locked()) message = R.string.ime_locked;
        else if (checkSelfPermission(RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            message = R.string.ime_need_mic;
        }
        status.setText(message);
        confirm.setEnabled(false);
    }

    // Torna alla tastiera di prima. Se Android non ne ricorda una, mostra l'elenco,
    // per non lasciare l'utente senza tasti.
    private void previous() {
        if (leaving) return;
        leaving = true;
        autoStart = false;
        ui.removeCallbacks(leave);
        if (!switchToPreviousInputMethod() && visible) {
            leaving = false;
            getSystemService(InputMethodManager.class).showInputMethodPicker();
        }
    }

    // Durante la dettatura Indietro equivale a Conferma. Da Android 13 si usa l'API pubblica
    // del gesto Indietro: il sistema la inoltra all'app sottostante con priorità massima, quindi
    // il gesto arriva alla tastiera e non chiude la schermata. Per le app che non usano ancora
    // quel gesto restano onKeyDown e onKeyUp, più sotto.
    // Il tipo è Object perché la classe non esiste prima di Android 13.
    private Object backCallback;
    private boolean backRegistered;

    private void registerBack() {
        if (backRegistered || active == null || Build.VERSION.SDK_INT < 33) return;
        android.window.OnBackInvokedCallback callback = () -> {
            if (active != null && current(active)) {
                stop();
            } else {
                // Il campo è cambiato mentre il gesto era in corso: la bozza non è più valida.
                // Indietro deve comunque avere un effetto, quindi chiude la tastiera.
                abort();
                idle(R.string.ime_ready);
                requestHideSelf(0);
            }
        };
        try {
            getWindow().getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY, callback);
            backCallback = callback;
            backRegistered = true;
        } catch (RuntimeException e) {
            // Senza il gesto la dettatura funziona lo stesso: si conferma con il pulsante.
            backCallback = null;
        }
    }

    private void unregisterBack() {
        if (!backRegistered) return;
        backRegistered = false;
        Object callback = backCallback;
        backCallback = null;
        if (callback == null || Build.VERSION.SDK_INT < 33) return;
        try {
            getWindow().getOnBackInvokedDispatcher()
                .unregisterOnBackInvokedCallback((android.window.OnBackInvokedCallback) callback);
        } catch (RuntimeException e) {
            // Finestra già chiusa: la registrazione è sparita insieme a lei.
        }
    }

    // Sessione attiva quando il tasto è stato premuto: al rilascio si conferma solo quella,
    // non un'altra iniziata nel frattempo.
    private Session backSession;

    @Override public boolean onKeyDown(int code, KeyEvent event) {
        if (code != KeyEvent.KEYCODE_BACK || active == null || !current(active))
            return super.onKeyDown(code, event);
        if (event.getRepeatCount() == 0) {
            backSession = active;
            event.startTracking();
        }
        return true;
    }

    @Override public boolean onKeyUp(int code, KeyEvent event) {
        if (code != KeyEvent.KEYCODE_BACK || backSession == null)
            return super.onKeyUp(code, event);
        Session pressed = backSession;
        backSession = null;
        if (!event.isCanceled() && current(pressed) && !pressed.stop) stop();
        return true;
    }

    // Ferma solo la registrazione: l'audio già in coda viene trascritto prima di inserire il testo.
    private void stop() {
        if (active == null) return;
        active.stop = true;
        confirm.setEnabled(false);
        status.setText(R.string.ime_finishing);
    }

    private void listen() {
        if (!visible || leaving || active != null) return;
        if (!allowed() || !isInputViewShown() || checkSelfPermission(RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            idle(R.string.ime_ready);
            return;
        }
        Session s = new Session(getCurrentInputConnection());
        active = s;
        registerBack();
        status.setKeepScreenOn(true);
        confirm.setEnabled(true);
        status.setText(R.string.ime_starting);
        preview.setHint(R.string.ime_hint);
        recorder.execute(() -> {
            try {
                capture(s);
            } catch (Exception e) {
                s.failed = true;
            } finally {
                s.captureDone = true;
            }
        });
        worker.execute(() -> record(s));
    }

    // Il modello resta caricato tra una dettatura e l'altra: riaprirlo ogni volta farebbe
    // aspettare. Viene usato solo dal thread worker, quindi non servono lock.
    private void record(Session s) {
        try {
            if (s.cancelled) return;
            if (engine == null) engine = new Engine();
            try (Engine.Stream stream = engine.open(this)) {
                if (s.cancelled) return;
                decode(s, stream);
                if (s.failed) throw new IllegalStateException();
                if (s.cancelled) return;
                ui.post(() -> {
                    if (current(s)) stop();
                });
                String text = stream.finish();
                ui.post(() -> finish(s, text, 0));
            }
        } catch (SecurityException | IllegalStateException | IllegalArgumentException e) {
            ui.post(() -> finish(s, "", R.string.ime_mic_error));
        } catch (Exception | LinkageError e) {
            ui.post(() -> finish(s, "", R.string.ime_model_error));
        } finally {
            s.stop = true;
            s.frames.clear();
        }
    }

    private void update(Session s, String draft, int peak, int left, long elapsed) {
        if (!current(s) || s.stop) return;
        // La radice quadrata rende visibile anche una voce bassa.
        level.push((float)Math.sqrt(peak / 32768f));
        if (draft != null) {
            preview.setText(draft);
            android.text.Layout layout = preview.getLayout();
            // Tiene in vista le ultime parole quando il testo supera l'altezza del riquadro.
            if (layout != null) preview.scrollTo(0, Math.max(0, layout.getHeight()
                - preview.getHeight() + preview.getCompoundPaddingTop() + preview.getCompoundPaddingBottom()));
        }
        String time = android.text.format.DateUtils.formatElapsedTime(elapsed);
        status.setText(s.silenced ? getString(R.string.ime_mic_busy) : left <= 3 ? getString(R.string.ime_stopping_time, left, time)
            : getString(R.string.ime_listening_time, time));
    }

    private void capture(Session s) throws Exception {
        if (s.cancelled || s.stop) return;
        int channel = AudioFormat.CHANNEL_IN_MONO;
        int format = AudioFormat.ENCODING_PCM_16BIT;
        int min = AudioRecord.getMinBufferSize(RATE, channel, format);
        if (min <= 0 || checkSelfPermission(RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) throw new IllegalStateException();
        // VOICE_RECOGNITION chiede al telefono l'audio adatto al riconoscimento vocale.
        // Il buffer è di almeno 2 secondi, per assorbire i rallentamenti.
        AudioRecord.Builder builder = new AudioRecord.Builder()
            .setAudioSource(MediaRecorder.AudioSource.VOICE_RECOGNITION)
            .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                .setChannelMask(channel).setEncoding(format).build())
            .setBufferSizeInBytes(Math.max(min, RATE * 4));
        // Se un'altra app sta già registrando (per esempio lo schermo), Android dà la precedenza a
        // lei e la tastiera riceve silenzio. Un ascolto dichiarato privato passa invece davanti,
        // a meno che anche l'altro sia privato: in quel caso si può solo avvisare.
        if (Build.VERSION.SDK_INT >= 30) builder.setPrivacySensitive(true);
        AudioRecord mic = builder.build();
        // 640 campioni a 16 kHz sono 40 ms, il blocco massimo accettato da bridge.c.
        short[] frame = new short[640];
        int n = 0;
        long nextCheck = 0;
        try {
            if (s.cancelled || s.stop) return;
            mic.startRecording();
            if (mic.getRecordingState() != AudioRecord.RECORDSTATE_RECORDING)
                throw new IllegalStateException();
            ui.post(() -> { if (current(s) && !s.stop) status.setText(R.string.ime_listening); });
            while (!s.cancelled && !s.stop) {
                // Lettura non bloccante, così Conferma e Annulla hanno effetto subito.
                int got = mic.read(frame, n, frame.length-n, AudioRecord.READ_NON_BLOCKING);
                if (got < 0) throw new IllegalStateException();
                if (got == 0) { SystemClock.sleep(10); continue; }
                n += got;
                if (n < frame.length) continue;
                // Coda piena: il telefono non sta al passo. Meglio un errore che un testo con dei buchi.
                if (!s.frames.offer(frame.clone())) throw new IllegalStateException();
                n = 0;
                // Può cambiare in qualsiasi momento, quindi si ricontrolla ogni mezzo secondo.
                long now = SystemClock.elapsedRealtime();
                if (Build.VERSION.SDK_INT >= 29 && now >= nextCheck) {
                    AudioRecordingConfiguration mine = mic.getActiveRecordingConfiguration();
                    s.silenced = mine != null && mine.isClientSilenced();
                    // Subito, senza aspettare che il modello sia carico.
                    if (s.silenced) ui.post(() -> {
                        if (current(s) && !s.stop) status.setText(R.string.ime_mic_busy);
                    });
                    nextCheck = now + 500;
                }
            }
            // L'ultimo blocco, anche se incompleto: può contenere la fine di una parola.
            if (n > 0 && !s.cancelled && !s.frames.offer(Arrays.copyOf(frame,n)))
                throw new IllegalStateException();
        } finally {
            mic.release();
            // Azzera l'audio appena non serve più.
            Arrays.fill(frame, (short)0);
        }
    }

    private void decode(Session s, Engine.Stream stream) throws Exception {
        int peak = 0;
        long total = 0, nextMeter = 0;
        while (!s.cancelled && !s.failed && (!s.captureDone || !s.frames.isEmpty())) {
            short[] frame = s.frames.poll(40, TimeUnit.MILLISECONDS);
            if (frame == null) continue;
            total += frame.length;
            for (short sample : frame) peak = Math.max(peak, Math.abs((int)sample));
            boolean changed = stream.push(frame,frame.length);
            Arrays.fill(frame, (short)0);
            int left = stream.secondsLeft();
            if (left <= 0) {
                s.stop = true;
                break;
            }
            long now = SystemClock.elapsedRealtime();
            // Aggiorna lo schermo quando cambia il testo, altrimenti al massimo ogni 100 ms.
            if (changed || now >= nextMeter) {
                String draft = changed ? stream.preview() : null;
                int volume = peak;
                long elapsed = total / RATE;
                ui.post(() -> update(s, draft, volume, left, elapsed));
                nextMeter = now + 100;
                peak = 0;
            }
        }
    }

    // Unico punto in cui il testo entra nel campo, e solo se la sessione è ancora valida.
    private void finish(Session s, String text, int error) {
        if (s != active) return;
        boolean valid = current(s);
        backSession = null;
        active = null;
        unregisterBack();
        status.setKeepScreenOn(false);
        if (!valid) { idle(R.string.ime_ready); return; }
        if (error != 0) { idle(error); return; }
        if (text.isEmpty()) {
            idle(R.string.ime_no_speech);
            previous();
            return;
        }
        // Un campo può scartare o accorciare il testo (per esempio per un limite di caratteri) senza
        // dirlo, e l'invio manderebbe solo quello che c'era prima. Si invia quindi quando il cursore
        // è avanzato di tutto il testo dettato. Se non succede entro mezzo secondo, niente invio.
        if (s.action != EditorInfo.IME_ACTION_NONE && selStart >= 0 && selEnd >= 0) {
            sending = s;
            sendAt = Math.min(selStart, selEnd) + text.length();
        }
        if (!s.connection.commitText(text, 1)) {
            sending = null;
            idle(R.string.ime_insert_error);
            return;
        }
        if (sending == null) {
            delivered(s);
            leave.run();
        } else ui.postDelayed(leave, 500);
    }

    // Testo e azione arrivano all'app con un po' di ritardo. Se intanto si cambia tastiera, Android
    // scarta quelli non ancora consegnati. Questa richiesta passa dalla stessa coda e aspetta la
    // risposta (al massimo 2 secondi), quindi quando torna sono arrivati. Non legge il testo.
    private static void delivered(Session s) { s.connection.getCursorCapsMode(0); }

    @Override public void onUpdateSelection(int oldStart, int oldEnd, int start, int end,
            int composingStart, int composingEnd) {
        super.onUpdateSelection(oldStart, oldEnd, start, end, composingStart, composingEnd);
        selStart = start;
        selEnd = end;
        Session s = sending;
        if (s == null || start != sendAt || end != sendAt) return;
        sending = null;
        if (visible && !leaving && allowed() && getCurrentInputConnection() == s.connection) {
            s.connection.performEditorAction(s.action);
            delivered(s);
        }
        leave.run();
    }

    // Annulla senza inserire nulla. Si può chiamare in qualsiasi momento, anche senza una dettatura.
    private void abort() {
        if (status != null) status.setKeepScreenOn(false);
        if (active != null) active.cancelled = true;
        if (preview != null) preview.setText("");
        backSession = null;
        active = null;
        unregisterBack();
        // Il campo è cambiato mentre si aspettava di inviare: niente invio, e si torna subito alla
        // tastiera di prima. Annullare soltanto l'attesa lascerebbe aperta la dettatura, ferma.
        if (sending == null) return;
        sending = null;
        ui.removeCallbacks(leave);
        ui.post(leave);
    }

    // Android può chiamare questi metodi in ordine diverso. La dettatura parte una sola volta per
    // ogni apertura della tastiera, mai perché l'app riavvia il campo, sposta il cursore su un
    // altro o arriva in ritardo un risultato.
    private void scheduleStart() {
        if (!autoStart || confirm == null) return;
        InputConnection connection = getCurrentInputConnection();
        confirm.post(() -> {
            if (!autoStart || !visible || !isInputViewShown()
                    || connection != getCurrentInputConnection()) return;
            autoStart = false;
            idle(R.string.ime_ready);
            listen();
        });
    }

    @Override public void onWindowShown() {
        super.onWindowShown();
        if (!visible) {
            visible = true;
            leaving = false;
            autoStart = true;
        }
        scheduleStart();
    }

    @Override public void onStartInput(EditorInfo info, boolean restarting) {
        abort();
        super.onStartInput(info, restarting);
        selStart = info.initialSelStart;
        selEnd = info.initialSelEnd;
        idle(R.string.ime_ready);
    }
    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        abort();
        super.onStartInputView(info, restarting);
        idle(R.string.ime_ready);
        scheduleStart();
    }
    @Override public void onFinishInputView(boolean finishing) { abort(); super.onFinishInputView(finishing); }
    @Override public void onFinishInput() { abort(); super.onFinishInput(); }
    @Override public void onWindowHidden() {
        boolean wasVisible = visible;
        visible = autoStart = false;
        abort();
        ui.removeCallbacks(leave);
        // Se la tastiera viene chiusa in altro modo, la prossima volta si riapre quella normale.
        if (wasVisible && !leaving) previous();
        super.onWindowHidden();
    }
    @Override public void onUnbindInput() { abort(); super.onUnbindInput(); }
    @Override public void onDestroy() {
        abort();
        ui.removeCallbacks(leave);
        // Il modello va liberato dallo stesso thread che lo usa, a lavoro finito.
        worker.execute(() -> { if (engine != null) engine.close(); });
        recorder.shutdown();
        worker.shutdown();
        super.onDestroy();
    }
}
