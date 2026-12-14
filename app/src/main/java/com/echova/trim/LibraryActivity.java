package com.echova.trim;

import android.content.Intent;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class LibraryActivity extends AppCompatActivity implements ClipAdapter.Actions {
    private final List<ClipStore.Clip> shown = new ArrayList<>();
    private ClipAdapter adapter;
    private EditText etSearch;
    private TextView tvCount, tvEmpty, chipAll, chipFav, chipSort;
    private boolean onlyFav;
    private int sort; // 0 newest, 1 name, 2 longest
    private MediaPlayer mp;
    private String playingId;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_library);
        Nav.setup(this, 1);
        etSearch = findViewById(R.id.et_search);
        tvCount = findViewById(R.id.tv_count);
        tvEmpty = findViewById(R.id.tv_empty);
        chipAll = findViewById(R.id.chip_all);
        chipFav = findViewById(R.id.chip_fav);
        chipSort = findViewById(R.id.chip_sort);
        ListView lv = findViewById(R.id.list);
        adapter = new ClipAdapter(this, shown, this);
        lv.setAdapter(adapter);

        chipAll.setOnClickListener(v -> { onlyFav = false; reload(); });
        chipFav.setOnClickListener(v -> { onlyFav = true; reload(); });
        chipSort.setOnClickListener(v -> { sort = (sort + 1) % 3; reload(); });
        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { reload(); }
            @Override public void afterTextChanged(Editable s) { }
        });
    }

    @Override
    protected void onResume() { super.onResume(); reload(); }

    @Override
    protected void onPause() { super.onPause(); stopPlay(); }

    private void reload() {
        String q = etSearch.getText().toString().trim().toLowerCase(Locale.US);
        List<ClipStore.Clip> all = ClipStore.load(this);
        shown.clear();
        for (ClipStore.Clip c : all) {
            if (onlyFav && !c.fav) continue;
            if (!q.isEmpty() && !(c.name.toLowerCase(Locale.US).contains(q) || c.tag.toLowerCase(Locale.US).contains(q))) continue;
            shown.add(c);
        }
        if (sort == 1) Collections.sort(shown, (x, y) -> x.name.compareToIgnoreCase(y.name));
        else if (sort == 2) Collections.sort(shown, (x, y) -> Long.compare(y.durationMs, x.durationMs));
        chipAll.setSelected(!onlyFav);
        chipFav.setSelected(onlyFav);
        chipSort.setText(sort == 0 ? "Sort: Newest" : sort == 1 ? "Sort: A–Z" : "Sort: Longest");
        tvCount.setText(all.size() + (all.size() == 1 ? " clip saved" : " clips saved"));
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void stopPlay() {
        if (mp != null) { try { mp.stop(); } catch (Exception ignored) { } mp.release(); mp = null; }
        playingId = null;
        if (adapter != null) adapter.setPlaying(null);
    }

    @Override
    public void onPlay(ClipStore.Clip c) {
        boolean same = c.id.equals(playingId);
        stopPlay();
        if (same) return;
        try {
            mp = new MediaPlayer();
            Uri u = ClipStore.uriOf(c);
            if ("content".equals(u.getScheme())) mp.setDataSource(this, u); else mp.setDataSource(c.uri);
            mp.setOnCompletionListener(m -> stopPlay());
            mp.prepare();
            mp.start();
            playingId = c.id;
            adapter.setPlaying(c.id);
        } catch (Exception e) {
            stopPlay();
            Toast.makeText(this, "Cannot play this file (moved or deleted?)", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onFav(ClipStore.Clip c) {
        c.fav = !c.fav;
        ClipStore.update(this, c);
        reload();
    }

    @Override
    public void onShare(ClipStore.Clip c) {
        try {
            Uri u = c.uri.startsWith("content://") ? Uri.parse(c.uri)
                    : FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", new File(c.uri));
            Intent i = new Intent(Intent.ACTION_SEND);
            i.setType("audio/wav");
            i.putExtra(Intent.EXTRA_STREAM, u);
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(i, "Share clip"));
        } catch (Exception e) {
            Toast.makeText(this, "Cannot share this file", Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public void onRename(final ClipStore.Clip c) {
        final EditText et = new EditText(this);
        et.setText(c.name);
        et.setSelectAllOnFocus(true);
        et.setSingleLine(true);
        new AlertDialog.Builder(this).setTitle("Rename clip").setView(et)
                .setPositiveButton("Save", (d, w) -> {
                    String n = Utils.clean(et.getText().toString());
                    if (n.isEmpty()) return;
                    stopPlay();
                    c.uri = FolderHelper.rename(this, c.uri, n, "wav");
                    c.name = n;
                    ClipStore.update(this, c);
                    reload();
                }).setNegativeButton("Cancel", null).show();
    }

    @Override
    public void onDelete(final ClipStore.Clip c) {
        if (!new Prefs(this).confirmDelete()) { doDelete(c); return; }
        new AlertDialog.Builder(this).setTitle("Delete clip?")
                .setMessage("\"" + c.name + "\" will be deleted from your folder too.")
                .setPositiveButton("Delete", (d, w) -> doDelete(c))
                .setNegativeButton("Cancel", null).show();
    }

    private void doDelete(ClipStore.Clip c) {
        stopPlay();
        FolderHelper.delete(this, c.uri);
        ClipStore.remove(this, c.id);
        reload();
    }
}
