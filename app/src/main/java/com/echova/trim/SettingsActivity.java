package com.echova.trim;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

public class SettingsActivity extends AppCompatActivity {
    private Prefs prefs;
    private ActivityResultLauncher<Uri> folderPicker;
    private static final String[] THEMES = {"Follow system", "Light", "Dark"};
    private static final String[] MODES = {"Original", "Clean", "SFX focus"};
    private static final String[] LENS = {"3 minutes", "6 minutes", "10 minutes", "15 minutes"};
    private static final int[] LEN_VAL = {3, 6, 10, 15};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_settings);
        prefs = new Prefs(this);
        Nav.setup(this, 2);

        folderPicker = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) { }
                prefs.putStr(Prefs.FOLDER, uri.toString());
                refresh();
            }
        });

        click(R.id.row_folder, v -> folderPicker.launch(null));
        click(R.id.row_folder_reset, v -> { prefs.putStr(Prefs.FOLDER, ""); refresh(); toast("Using the default folder"); });
        click(R.id.row_maxlen, v -> {
            int cur = 1;
            for (int i = 0; i < LEN_VAL.length; i++) if (LEN_VAL[i] == prefs.maxMin()) cur = i;
            new AlertDialog.Builder(this).setTitle("Maximum import length")
                    .setSingleChoiceItems(LENS, cur, (d, w) -> { prefs.putInt(Prefs.MAX_MIN, LEN_VAL[w]); d.dismiss(); refresh(); }).show();
        });
        click(R.id.row_prefix, v -> {
            final EditText et = new EditText(this);
            et.setText(prefs.prefix());
            et.setSingleLine(true);
            new AlertDialog.Builder(this).setTitle("File name prefix").setView(et)
                    .setPositiveButton("Save", (d, w) -> {
                        String p = Utils.clean(et.getText().toString());
                        prefs.putStr(Prefs.PREFIX, p.isEmpty() ? "echova" : p);
                        refresh();
                    }).setNegativeButton("Cancel", null).show();
        });
        click(R.id.row_enh_mode, v -> new AlertDialog.Builder(this).setTitle("Default enhance mode")
                .setSingleChoiceItems(MODES, prefs.enhMode(), (d, w) -> { prefs.putInt(Prefs.ENH_MODE, w); d.dismiss(); refresh(); }).show());
        click(R.id.row_theme, v -> new AlertDialog.Builder(this).setTitle("Theme")
                .setSingleChoiceItems(THEMES, prefs.theme(), (d, w) -> {
                    prefs.putInt(Prefs.THEME, w);
                    d.dismiss();
                    EchovaApp.applyTheme(w);
                }).show());
        click(R.id.row_clear_cache, v -> { Utils.deleteOld(this); refresh(); toast("Import cache cleared"); });
        click(R.id.row_clear_lib, v -> new AlertDialog.Builder(this).setTitle("Clear library list?")
                .setMessage("This removes clips from the Echova library list only. Your audio files stay in your folder.")
                .setPositiveButton("Clear", (d, w) -> { ClipStore.clear(this); toast("Library list cleared"); })
                .setNegativeButton("Cancel", null).show());
        click(R.id.row_reset, v -> new AlertDialog.Builder(this).setTitle("Reset all settings?")
                .setMessage("Your saved clips are not deleted.")
                .setPositiveButton("Reset", (d, w) -> {
                    prefs.raw().edit().clear().apply();
                    EchovaApp.applyTheme(0);
                    recreate();
                }).setNegativeButton("Cancel", null).show());
        click(R.id.row_about, v -> startActivity(new Intent(this, AboutActivity.class)));

        sw(R.id.sw_mono, Prefs.MONO, false);
        sw(R.id.sw_normalize, Prefs.NORMALIZE, true);
        sw(R.id.sw_loop, Prefs.LOOP, false);
        sw(R.id.sw_autoplay, Prefs.AUTOPLAY, true);
        sw(R.id.sw_haptic, Prefs.HAPTIC, true);
        sw(R.id.sw_keepon, Prefs.KEEP_ON, true);
        sw(R.id.sw_confirm, Prefs.CONFIRM_DEL, true);
        seek(R.id.seek_strength, R.id.tv_strength_val, Prefs.STRENGTH, 60, "%");
        seek(R.id.seek_fin, R.id.tv_fin_val, Prefs.FADE_IN, 8, " ms");
        seek(R.id.seek_fout, R.id.tv_fout_val, Prefs.FADE_OUT, 30, " ms");
        refresh();
    }

    private void refresh() {
        txt(R.id.tv_folder_val, FolderHelper.label(this));
        txt(R.id.tv_maxlen_val, prefs.maxMin() + " min");
        txt(R.id.tv_prefix_val, prefs.prefix());
        txt(R.id.tv_enh_mode_val, MODES[Math.max(0, Math.min(2, prefs.enhMode()))]);
        txt(R.id.tv_theme_val, THEMES[Math.max(0, Math.min(2, prefs.theme()))]);
        txt(R.id.tv_cache_val, Utils.sizeStr(Utils.cacheSize(this)));
    }

    private void txt(int id, String s) { ((TextView) findViewById(id)).setText(s); }
    private void click(int id, View.OnClickListener l) { findViewById(id).setOnClickListener(x -> { Utils.tick(this, x); l.onClick(x); }); }
    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_SHORT).show(); }

    private void sw(int id, final String key, boolean def) {
        SwitchCompat s = findViewById(id);
        s.setChecked(prefs.getBool(key, def));
        s.setOnCheckedChangeListener((v, on) -> prefs.putBool(key, on));
    }

    private void seek(int id, int valId, final String key, int def, final String unit) {
        SeekBar sb = findViewById(id);
        final TextView tv = findViewById(valId);
        int v = prefs.getInt(key, def);
        sb.setProgress(v);
        tv.setText(v + unit);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean user) { tv.setText(p + unit); if (user) prefs.putInt(key, p); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
    }
}
