package com.echova.trim;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.List;

public class ClipAdapter extends BaseAdapter {
    public interface Actions {
        void onPlay(ClipStore.Clip c);
        void onFav(ClipStore.Clip c);
        void onShare(ClipStore.Clip c);
        void onRename(ClipStore.Clip c);
        void onDelete(ClipStore.Clip c);
    }

    private final Context ctx;
    private final List<ClipStore.Clip> items;
    private final Actions actions;
    private String playingId;

    public ClipAdapter(Context c, List<ClipStore.Clip> items, Actions a) {
        ctx = c; this.items = items; actions = a;
    }

    public void setPlaying(String id) { playingId = id; notifyDataSetChanged(); }

    @Override public int getCount() { return items.size(); }
    @Override public Object getItem(int i) { return items.get(i); }
    @Override public long getItemId(int i) { return i; }

    @Override
    public View getView(int pos, View v, ViewGroup parent) {
        if (v == null) v = LayoutInflater.from(ctx).inflate(R.layout.item_clip, parent, false);
        final ClipStore.Clip c = items.get(pos);
        ((TextView) v.findViewById(R.id.tv_name)).setText(c.name);
        String meta = Utils.fmt(c.durationMs) + "  •  " + Utils.sizeStr(c.sizeBytes);
        if (c.tag != null && !c.tag.isEmpty()) meta += "  •  #" + c.tag;
        ((TextView) v.findViewById(R.id.tv_meta)).setText(meta);
        ((ImageView) v.findViewById(R.id.btn_play)).setImageResource(c.id.equals(playingId) ? R.drawable.ic_stop : R.drawable.ic_play);
        ((ImageView) v.findViewById(R.id.btn_fav)).setImageResource(c.fav ? R.drawable.ic_star : R.drawable.ic_star_outline);
        v.findViewById(R.id.btn_play).setOnClickListener(x -> actions.onPlay(c));
        v.findViewById(R.id.btn_fav).setOnClickListener(x -> actions.onFav(c));
        v.findViewById(R.id.btn_share).setOnClickListener(x -> actions.onShare(c));
        v.findViewById(R.id.btn_rename).setOnClickListener(x -> actions.onRename(c));
        v.findViewById(R.id.btn_delete).setOnClickListener(x -> actions.onDelete(c));
        return v;
    }
}
