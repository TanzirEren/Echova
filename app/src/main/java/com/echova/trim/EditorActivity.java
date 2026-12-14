package com.echova.trim;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.widget.SwitchCompat;

public class EditorActivity extends AppCompatActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private final ClipPlayer player = new ClipPlayer();
    private Prefs prefs;

    private WaveformView wave;
    private TextView tvStart, tvEnd, tvLen, tvNow, tvStrength, tvEnhStatus, tvFin, tvFout, tvFolder, tvSource;
    private TextView btnPlaySel, btnPlayAll, chipLoop, chipOrig, chipClean, chipSfx, btnSave;
    private EditText etName, etTag;
    private SeekBar seekStrength, seekFin, seekFout;
    private SwitchCompat swEnh, swNorm;
    private View loading;
    private TextView loadText;

    private short[] orig, enh;
    private float[] pkOrig, pkEnh;
    private int sr, ch;
    private long total, selS, selE;
    private int mode, gen;
    private boolean useEnh, loaded, playingSel, playingAll;
    private String srcTitle = "";
    private ActivityResultLauncher<Uri> folderPicker;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_editor);
        prefs = new Prefs(this);
        if (prefs.keepOn()) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        wave = findViewById(R.id.wave);
        tvStart = findViewById(R.id.tv_start); tvEnd = findViewById(R.id.tv_end); tvLen = findViewById(R.id.tv_len);
        tvNow = findViewById(R.id.tv_now); tvStrength = findViewById(R.id.tv_strength);
        tvEnhStatus = findViewById(R.id.tv_enh_status); tvFin = findViewById(R.id.tv_fin); tvFout = findViewById(R.id.tv_fout);
        tvFolder = findViewById(R.id.tv_folder); tvSource = findViewById(R.id.tv_source);
        btnPlaySel = findViewById(R.id.btn_play_sel); btnPlayAll = findViewById(R.id.btn_play_all);
        chipLoop = findViewById(R.id.chip_loop); chipOrig = findViewById(R.id.chip_orig);
        chipClean = findViewById(R.id.chip_clean); chipSfx = findViewById(R.id.chip_sfx); btnSave = findViewById(R.id.btn_save);
        etName = findViewById(R.id.et_name); etTag = findViewById(R.id.et_tag);
        seekStrength = findViewById(R.id.seek_strength); seekFin = findViewById(R.id.seek_fin); seekFout = findViewById(R.id.seek_fout);
        swEnh = findViewById(R.id.sw_enh); swNorm = findViewById(R.id.sw_norm);
        loading = findViewById(R.id.loading); loadText = findViewById(R.id.loading_text);
        findViewById(R.id.btn_cancel).setVisibility(View.GONE);

        srcTitle = getIntent().getStringExtra("title");
        if (srcTitle == null) srcTitle = "";
        tvSource.setText(srcTitle);

        mode = prefs.enhMode();
        seekStrength.setProgress(prefs.strength());
        tvStrength.setText(prefs.strength() + "%");
        seekFin.setProgress(prefs.fadeIn()); tvFin.setText(prefs.fadeIn() + " ms");
        seekFout.setProgress(prefs.fadeOut()); tvFout.setText(prefs.fadeOut() + " ms");
        swNorm.setChecked(prefs.normalize());
        chipLoop.setSelected(prefs.loop());
        updateChips();
        tvFolder.setText(FolderHelper.label(this));

        folderPicker = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) { }
                prefs.putStr(Prefs.FOLDER, uri.toString());
                tvFolder.setText(FolderHelper.label(this));
            }
        });

        wave.setListener(new WaveformView.Listener() {
            @Override public void onSelection(long s, long e) { selS = s; selE = e; updateTimes(); }
            @Override public void onSeek(long frame) { tvNow.setText(Utils.fmt(frame * 1000L / sr)); }
        });

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        findViewById(R.id.btn_zoom_in).setOnClickListener(v -> wave.zoomBy(1.8f));
        findViewById(R.id.btn_zoom_out).setOnClickListener(v -> wave.zoomBy(1f / 1.8f));
        findViewById(R.id.btn_zoom_fit).setOnClickListener(v -> wave.zoomFit());
        findViewById(R.id.btn_zoom_sel).setOnClickListener(v -> wave.zoomToSelection());
        btnPlaySel.setOnClickListener(v -> { Utils.tick(this, v); toggleSel(); });
        btnPlayAll.setOnClickListener(v -> { Utils.tick(this, v); toggleAll(); });
        chipLoop.setOnClickListener(v -> {
            chipLoop.setSelected(!chipLoop.isSelected());
            player.setLoop(chipLoop.isSelected());
            if (player.isPlaying() && playingSel) restart();
        });
        findViewById(R.id.btn_set_start).setOnClickListener(v -> {
            if (!loaded) return;
            long p = currentPos();
            selS = Math.max(0, Math.min(p, selE - Math.max(1, sr / 100)));
            wave.setSelection(selS, selE); updateTimes();
        });
        findViewById(R.id.btn_set_end).setOnClickListener(v -> {
            if (!loaded) return;
            long p = currentPos();
            selE = Math.min(total, Math.max(p, selS + Math.max(1, sr / 100)));
            wave.setSelection(selS, selE); updateTimes();
        });
        chipOrig.setOnClickListener(v -> setMode(Enhancer.ORIGINAL));
        chipClean.setOnClickListener(v -> setMode(Enhancer.CLEAN));
        chipSfx.setOnClickListener(v -> setMode(Enhancer.SFX));
        swEnh.setOnCheckedChangeListener((v, on) -> {
            if (!loaded) return;
            if (on && mode == Enhancer.ORIGINAL) {
                swEnh.setChecked(false);
                toast("Choose Clean or SFX focus first");
                return;
            }
            applyVersion(on);
        });
        seekStrength.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { tvStrength.setText(p + "%"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { if (loaded && mode != Enhancer.ORIGINAL) recompute(); }
        });
        seekFin.setOnSeekBarChangeListener(label(tvFin));
        seekFout.setOnSeekBarChangeListener(label(tvFout));
        findViewById(R.id.btn_change_folder).setOnClickListener(v -> folderPicker.launch(null));
        btnSave.setOnClickListener(v -> { Utils.tick(this, v); saveClip(); });

        startLoad(getIntent().getStringExtra("path"));
    }

    private SeekBar.OnSeekBarChangeListener label(final TextView tv) {
        return new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int p, boolean u) { tv.setText(p + " ms"); }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        };
    }

    // ---------------------------------------------------------------- loading

    private void startLoad(final String path) {
        loadText.setText("Reading audio…");
        loading.setVisibility(View.VISIBLE);
        final int m = mode;
        final float st = prefs.strength() / 100f;
        new Thread(() -> {
            try {
                AudioDecoder.Result r = AudioDecoder.decode(path, prefs.maxMin() * 60,
                        pct -> ui.post(() -> loadText.setText("Reading audio… " + pct + "%")));
                ui.post(() -> loadText.setText("Enhancing…"));
                short[] e = Enhancer.process(r.data, r.sampleRate, r.channels, m, st);
                float[] p1 = WaveformView.buildPeaks(r.data, r.channels);
                float[] p2 = e == r.data ? p1 : WaveformView.buildPeaks(e, r.channels);
                ui.post(() -> onLoaded(r, e, p1, p2));
            } catch (Throwable t) {
                String msg = t instanceof OutOfMemoryError ? "File is too big for this phone. Lower the max length in Settings." : t.getMessage();
                ui.post(() -> {
                    loading.setVisibility(View.GONE);
                    toast(msg == null ? "Could not read this file" : msg);
                    finish();
                });
            }
        }).start();
    }

    private void onLoaded(AudioDecoder.Result r, short[] e, float[] p1, float[] p2) {
        orig = r.data; enh = e; pkOrig = p1; pkEnh = p2; sr = r.sampleRate; ch = r.channels;
        total = orig.length / ch;
        useEnh = mode != Enhancer.ORIGINAL;
        swEnh.setChecked(useEnh);
        wave.init(total, sr);
        wave.setPeaks(useEnh ? pkEnh : pkOrig);
        long maxSel = total <= sr * 60L ? total : sr * 5L;
        selS = 0; selE = Math.min(total, maxSel);
        wave.setSelection(selS, selE);
        player.setData(useEnh ? enh : orig, sr, ch);
        player.setLoop(chipLoop.isSelected());
        loaded = true;
        loading.setVisibility(View.GONE);
        updateTimes();
        updateEnhStatus();
        if (r.truncated) toast("Long file: only the first " + prefs.maxMin() + " minutes were loaded (change in Settings).");
        if (prefs.autoplay()) startAll(0);
    }

    // ---------------------------------------------------------------- enhance

    private void updateChips() {
        chipOrig.setSelected(mode == Enhancer.ORIGINAL);
        chipClean.setSelected(mode == Enhancer.CLEAN);
        chipSfx.setSelected(mode == Enhancer.SFX);
    }

    private void updateEnhStatus() {
        String s;
        if (mode == Enhancer.ORIGINAL) s = "Original audio. Pick Clean or SFX focus to enhance.";
        else if (mode == Enhancer.CLEAN) s = "Clean: rumble removed, quiet noise reduced, loudness balanced.";
        else s = ch == 2 ? "SFX focus: centre voice is reduced so wide effects stand out."
                : "SFX focus (mono file): low rumble and voice body are reduced.";
        tvEnhStatus.setText(s);
    }

    private void setMode(int m) {
        if (!loaded || m == mode) return;
        mode = m;
        updateChips();
        updateEnhStatus();
        if (m == Enhancer.ORIGINAL) {
            enh = orig; pkEnh = pkOrig;
            swEnh.setChecked(false);
            applyVersion(false);
        } else recompute();
    }

    private void recompute() {
        final int my = ++gen;
        final int m = mode;
        final float st = seekStrength.getProgress() / 100f;
        tvEnhStatus.setText("Enhancing…");
        new Thread(() -> {
            try {
                short[] e = Enhancer.process(orig, sr, ch, m, st);
                float[] p = WaveformView.buildPeaks(e, ch);
                ui.post(() -> {
                    if (my != gen) return;
                    enh = e; pkEnh = p;
                    updateEnhStatus();
                    if (swEnh.isChecked()) applyVersion(true); else swEnh.setChecked(true);
                });
            } catch (Throwable t) {
                ui.post(() -> toast("Enhance failed (not enough memory)"));
            }
        }).start();
    }

    private void applyVersion(boolean enhanced) {
        boolean was = player.isPlaying();
        boolean sel = playingSel;
        long pos = currentPos();
        useEnh = enhanced;
        player.setData(useEnh ? enh : orig, sr, ch);
        wave.setPeaks(useEnh ? pkEnh : pkOrig);
        if (was) { if (sel) startSel(); else startAll(pos); } else setPlayUi(false, false);
    }

    // ---------------------------------------------------------------- playback

    private long currentPos() {
        return player.isPlaying() ? player.getPositionFrame() : wave.getPlayhead();
    }

    private void toggleSel() {
        if (!loaded) return;
        if (player.isPlaying() && playingSel) { stopPlay(); return; }
        startSel();
    }

    private void toggleAll() {
        if (!loaded) return;
        if (player.isPlaying() && playingAll) { stopPlay(); return; }
        long p = wave.getPlayhead();
        startAll(p >= total - 1 ? 0 : p);
    }

    private void startSel() {
        player.setLoop(chipLoop.isSelected());
        player.play((int) selS, (int) selE, chipLoop.isSelected());
        setPlayUi(true, false);
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    private void startAll(long from) {
        if (!loaded) return;
        player.play((int) Math.max(0, Math.min(from, total - 1)), (int) total, false);
        setPlayUi(false, true);
        ui.removeCallbacks(tick);
        ui.post(tick);
    }

    private void restart() { if (playingSel) startSel(); }

    private void stopPlay() {
        player.stop();
        ui.removeCallbacks(tick);
        setPlayUi(false, false);
    }

    private void setPlayUi(boolean sel, boolean all) {
        playingSel = sel; playingAll = all;
        btnPlaySel.setText(sel ? "Stop" : "Play selection");
        btnPlayAll.setText(all ? "Stop" : "Play all");
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (player.isPlaying()) {
                long p = player.getPositionFrame();
                wave.setPlayhead(p);
                tvNow.setText(Utils.fmt(p * 1000L / sr));
                ui.postDelayed(this, 40);
            } else if (playingSel || playingAll) {
                setPlayUi(false, false);
            }
        }
    };

    private void updateTimes() {
        tvStart.setText(Utils.fmt(selS * 1000L / sr));
        tvEnd.setText(Utils.fmt(selE * 1000L / sr));
        tvLen.setText(String.format(java.util.Locale.US, "%.2f s", (selE - selS) / (double) sr));
    }

    // ---------------------------------------------------------------- saving

    private void saveClip() {
        if (!loaded) return;
        if (selE - selS < sr / 50) { toast("Selection is too short"); return; }
        if (player.isPlaying()) stopPlay();
        final String nameIn = etName.getText().toString().trim();
        final String tag = etTag.getText().toString().trim().replace("#", "");
        final short[] src = useEnh ? enh : orig;
        final int sF = (int) selS, eF = (int) selE;
        final int fin = seekFin.getProgress(), fout = seekFout.getProgress();
        final boolean norm = swNorm.isChecked(), mono = prefs.mono();
        btnSave.setEnabled(false);
        btnSave.setText("Saving…");
        new Thread(() -> {
            try {
                int frames = eF - sF;
                short[] clip = new short[frames * ch];
                System.arraycopy(src, sF * ch, clip, 0, frames * ch);
                int outCh = ch;
                if (mono && ch == 2) {
                    short[] m = new short[frames];
                    for (int i = 0; i < frames; i++) m[i] = (short) ((clip[2 * i] + clip[2 * i + 1]) / 2);
                    clip = m; outCh = 1;
                }
                fade(clip, outCh, fin, fout);
                if (norm) normalize(clip);
                String base = nameIn.isEmpty() ? prefs.prefix() + "_" + prefs.nextCounter() : Utils.clean(nameIn);
                if (base.isEmpty()) base = prefs.prefix() + "_" + prefs.nextCounter();
                FolderHelper.Out out = FolderHelper.create(this, base, "wav");
                WavWriter.write(out.stream, clip, sr, outCh);

                ClipStore.Clip c = new ClipStore.Clip();
                c.id = String.valueOf(System.currentTimeMillis());
                c.name = base; c.tag = tag; c.uri = out.location; c.source = srcTitle;
                c.durationMs = frames * 1000L / sr; c.created = System.currentTimeMillis();
                c.sizeBytes = 44L + clip.length * 2L;
                ClipStore.add(this, c);
                final String shown = out.fileName;
                ui.post(() -> {
                    btnSave.setEnabled(true); btnSave.setText("Save clip");
                    etName.setText("");
                    toast("Saved: " + shown);
                });
            } catch (Throwable t) {
                final String msg = t.getMessage();
                ui.post(() -> {
                    btnSave.setEnabled(true); btnSave.setText("Save clip");
                    toast("Save failed: " + (msg == null ? "unknown error" : msg));
                });
            }
        }).start();
    }

    private void fade(short[] d, int c, int inMs, int outMs) {
        int frames = d.length / c;
        int fi = (int) (inMs * (long) sr / 1000), fo = (int) (outMs * (long) sr / 1000);
        if (fi + fo > frames) { float k = frames / (float) Math.max(1, fi + fo); fi = (int) (fi * k); fo = (int) (fo * k); }
        for (int i = 0; i < fi; i++) {
            float g = i / (float) fi; g = g * g * (3 - 2 * g);
            for (int k = 0; k < c; k++) d[i * c + k] = (short) (d[i * c + k] * g);
        }
        for (int i = 0; i < fo; i++) {
            float g = i / (float) fo; g = g * g * (3 - 2 * g);
            int idx = frames - 1 - i;
            for (int k = 0; k < c; k++) d[idx * c + k] = (short) (d[idx * c + k] * g);
        }
    }

    private void normalize(short[] d) {
        int pk = 0;
        for (short v : d) { int a = Math.abs((int) v); if (a > pk) pk = a; }
        if (pk < 50) return;
        float scale = Math.min(12f, 0.95f * 32767f / pk);
        for (int i = 0; i < d.length; i++) {
            int q = Math.round(d[i] * scale);
            d[i] = (short) Math.max(-32768, Math.min(32767, q));
        }
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }

    @Override protected void onPause() { super.onPause(); if (loaded) stopPlay(); }

    @Override protected void onDestroy() {
        super.onDestroy();
        gen++;
        player.stop();
        ui.removeCallbacksAndMessages(null);
    }
}
