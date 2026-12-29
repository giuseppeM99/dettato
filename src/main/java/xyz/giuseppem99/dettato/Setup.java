package xyz.giuseppem99.dettato;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Insets;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import static android.Manifest.permission.RECORD_AUDIO;

/** Schermata iniziale: guida ai due permessi necessari e fa provare la tastiera. */
public final class Setup extends Activity {
    // Vero dopo un rifiuto definitivo del microfono.
    private boolean micBlocked;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.setup);
        fitSystemBars(findViewById(R.id.root));
        findViewById(R.id.mic_action).setOnClickListener(v -> {
            if (micBlocked) startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:" + getPackageName())));
            else requestPermissions(new String[]{RECORD_AUDIO}, 1);
        });
        findViewById(R.id.ime_action).setOnClickListener(v ->
            startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
        findViewById(R.id.try_action).setOnClickListener(v -> {
            View field = findViewById(R.id.try_field);
            field.requestFocus();
            InputMethodManager imm = getSystemService(InputMethodManager.class);
            imm.showSoftInput(field, 0);
            // Un'app non può attivare da sola una tastiera: la scelta spetta all'utente.
            imm.showInputMethodPicker();
        });
        findViewById(R.id.licenses).setOnClickListener(v -> new AlertDialog.Builder(this)
            .setTitle(R.string.licenses).setMessage(notice()).setPositiveButton(R.string.close, null).show());
        ((TextView)findViewById(R.id.version)).setText(getString(R.string.version, version()));
    }

    // Da Android 15 la finestra arriva sotto le barre di sistema e la tastiera.
    private static void fitSystemBars(View root) {
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                    | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            }
            return insets;
        });
    }

    // I passi si completano nelle impostazioni di Android: al ritorno si ricontrolla tutto.
    @Override public void onResume() {
        super.onResume();
        refresh();
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        // Dopo un rifiuto definitivo Android non mostra più la richiesta: resta la pagina dei permessi.
        micBlocked = results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED
            && !shouldShowRequestPermissionRationale(RECORD_AUDIO);
        refresh();
    }

    private void refresh() {
        boolean mic = checkSelfPermission(RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
        boolean ime = imeEnabled();
        step(R.id.mic_mark, "1", R.id.mic_text, R.string.step_mic_todo, R.string.step_mic_done, R.id.mic_action, mic);
        step(R.id.ime_mark, "2", R.id.ime_text, R.string.step_ime_todo, R.string.step_ime_done, R.id.ime_action, ime);
        ((Button)findViewById(R.id.mic_action)).setText(micBlocked ? R.string.step_mic_settings : R.string.step_mic_action);
        findViewById(R.id.try_card).setVisibility(mic && ime ? View.VISIBLE : View.GONE);
    }

    private void step(int mark, String number, int text, int todo, int doneText, int action, boolean done) {
        TextView badge = findViewById(mark);
        badge.setText(done ? getString(R.string.step_done_mark) : number);
        badge.setActivated(done);
        ((TextView)findViewById(text)).setText(done ? doneText : todo);
        findViewById(action).setVisibility(done ? View.GONE : View.VISIBLE);
    }

    // Chiede ad Android l'elenco delle tastiere attive, invece di ricordare se il pulsante
    // è stato premuto: l'utente può attivarla o disattivarla quando vuole.
    private boolean imeEnabled() {
        for (InputMethodInfo info : getSystemService(InputMethodManager.class).getEnabledInputMethodList())
            if (info.getPackageName().equals(getPackageName())) return true;
        return false;
    }

    // Versione e numero di build, per esempio 1.1-b15.
    private String version() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return info.versionName + "-b" + info.getLongVersionCode();
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private String notice() {
        try (InputStream in = getAssets().open("NOTICE.txt")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
