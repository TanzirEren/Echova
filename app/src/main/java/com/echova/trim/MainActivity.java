package com.echova.trim;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import java.io.File;
import java.util.List;

public class MainActivity extends AppCompatActivity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile boolean cancelled;
    private View loading;
    private TextView loadText, tvFolder, tvRecentEmpty;
    private EditText etLink;
    private LinearLayout llRecent;
    private ActivityResultLauncher<String[]> filePicker;
    private ActivityResultLauncher<Uri> folderPicker;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);
        Nav.setup(this, 0);
        loading = findViewById(R.id.loading);
        loadText = findViewById(R.id.loading_text);
        tvFolder = findViewById(R.id.tv_folder);
        tvRecentEmpty = findViewById(R.id.tv_recent_empty);
        etLink = findViewById(R.id.et_link);
        llRecent = findViewById(R.id.ll_recent);

        filePicker = registerForActivityResult(new ActivityResultContracts.OpenDocument(), uri -> {
            if (uri != null) importUri(uri);
        });
        folderPicker = registerForActivityResult(new ActivityResultContracts.OpenDocumentTree(), uri -> {
            if (uri != null) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                } catch (Exception ignored) { }
                new Prefs(this).putStr(Prefs.FOLDER, uri.toString());
                refresh();
            }
        });

        findViewById(R.id.btn_choose).setOnClickListener(v -> { Utils.tick(this, v); filePicker.launch(new String[]{"audio/*", "video/*"}); });
        findViewById(R.id.btn_folder).setOnClickListener(v -> { Utils.tick(this, v); folderPicker.launch(null); });
        findViewById(R.id.btn_open_library).setOnClickListener(v -> startActivity(new Intent(this, LibraryActivity.class)));
        findViewById(R.id.btn_paste).setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData d = cm == null ? null : cm.getPrimaryClip();
            if (d != null && d.getItemCount() > 0 && d.getItemAt(0).getText() != null) {
                etLink.setText(d.getItemAt(0).getText().toString());
            } else toast("Clipboard is empty");
        });
        findViewById(R.id.btn_fetch).setOnClickListener(v -> {
            Utils.tick(this, v);
            fetchUrl(etLink.getText().toString());
        });
        findViewById(R.id.btn_cancel).setOnClickListener(v -> { cancelled = true; loadText.setText("Cancelling…"); });
        handleIncoming(getIntent());
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        handleIncoming(i);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        tvFolder.setText(FolderHelper.label(this));
        List<ClipStore.Clip> all = ClipStore.load(this);
        llRecent.removeAllViews();
        tvRecentEmpty.setVisibility(all.isEmpty() ? View.VISIBLE : View.GONE);
        for (int i = 0; i < Math.min(3, all.size()); i++) {
            ClipStore.Clip c = all.get(i);
            TextView t = new TextView(this);
            t.setTextAppearance(this, R.style.Text_Body);
            t.setText("♪  " + c.name + "   ·   " + Utils.fmt(c.durationMs));
            t.setPadding(0, 10, 0, 10);
            t.setSingleLine(true);
            t.setOnClickListener(v -> startActivity(new Intent(this, LibraryActivity.class)));
            llRecent.addView(t);
        }
    }

    private void handleIncoming(Intent i) {
        if (i == null || !Intent.ACTION_SEND.equals(i.getAction())) return;
        String type = i.getType() == null ? "" : i.getType();
        setIntent(new Intent());
        if (type.startsWith("text/")) {
            String url = Utils.firstUrl(i.getStringExtra(Intent.EXTRA_TEXT));
            if (url != null) { etLink.setText(url); fetchUrl(url); }
        } else {
            Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
            if (u != null) importUri(u);
        }
    }

    private void showLoading(String msg, boolean cancellable) {
        cancelled = false;
        loadText.setText(msg);
        findViewById(R.id.btn_cancel).setVisibility(cancellable ? View.VISIBLE : View.GONE);
        loading.setVisibility(View.VISIBLE);
    }

    private void hideLoading() { loading.setVisibility(View.GONE); }

    private void importUri(final Uri uri) {
        showLoading("Preparing file…", false);
        new Thread(() -> {
            try {
                String name = Utils.displayName(this, uri);
                Utils.deleteOld(this);
                File f = Utils.copyToCache(this, uri);
                ui.post(() -> { hideLoading(); openEditor(f, name); });
            } catch (Throwable t) {
                ui.post(() -> { hideLoading(); toast("Could not open file: " + t.getMessage()); });
            }
        }).start();
    }

    private void fetchUrl(String text) {
        final String url = Utils.firstUrl(text);
        if (url == null) { toast("Paste a valid link first"); return; }
        showLoading("Connecting…", true);
        new Thread(() -> {
            try {
                Utils.deleteOld(this);
                File f = UrlFetcher.fetch(this, url, new UrlFetcher.Cb() {
                    @Override public void progress(String m) { ui.post(() -> loadText.setText(m)); }
                    @Override public boolean cancelled() { return cancelled; }
                });
                ui.post(() -> { hideLoading(); openEditor(f, "Link video"); });
            } catch (Throwable t) {
                ui.post(() -> { hideLoading(); toast(t.getMessage() == null ? "Download failed" : t.getMessage()); });
            }
        }).start();
    }

    private void openEditor(File f, String name) {
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra("path", f.getAbsolutePath());
        i.putExtra("title", name);
        startActivity(i);
    }

    private void toast(String m) { Toast.makeText(this, m, Toast.LENGTH_LONG).show(); }
}
