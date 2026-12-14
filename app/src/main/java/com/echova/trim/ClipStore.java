package com.echova.trim;

import android.content.Context;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class ClipStore {
    private ClipStore() {}

    public static class Clip {
        public String id, name, tag = "", uri, source = "";
        public long durationMs, created, sizeBytes;
        public boolean fav;
    }

    private static final String SP = "echova_lib", KEY = "clips";

    public static synchronized List<Clip> load(Context c) {
        List<Clip> list = new ArrayList<>();
        try {
            JSONArray a = new JSONArray(c.getSharedPreferences(SP, Context.MODE_PRIVATE).getString(KEY, "[]"));
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.getJSONObject(i);
                Clip k = new Clip();
                k.id = o.getString("id"); k.name = o.optString("name"); k.tag = o.optString("tag");
                k.uri = o.getString("uri"); k.source = o.optString("source");
                k.durationMs = o.optLong("dur"); k.created = o.optLong("created");
                k.sizeBytes = o.optLong("size"); k.fav = o.optBoolean("fav");
                list.add(k);
            }
        } catch (Exception ignored) { }
        return list;
    }

    public static synchronized void saveAll(Context c, List<Clip> list) {
        try {
            JSONArray a = new JSONArray();
            for (Clip k : list) {
                JSONObject o = new JSONObject();
                o.put("id", k.id); o.put("name", k.name); o.put("tag", k.tag); o.put("uri", k.uri);
                o.put("source", k.source); o.put("dur", k.durationMs); o.put("created", k.created);
                o.put("size", k.sizeBytes); o.put("fav", k.fav);
                a.put(o);
            }
            c.getSharedPreferences(SP, Context.MODE_PRIVATE).edit().putString(KEY, a.toString()).apply();
        } catch (Exception ignored) { }
    }

    public static void add(Context c, Clip k) {
        List<Clip> l = load(c);
        l.add(0, k);
        saveAll(c, l);
    }

    public static void update(Context c, Clip k) {
        List<Clip> l = load(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(k.id)) { l.set(i, k); break; }
        saveAll(c, l);
    }

    public static void remove(Context c, String id) {
        List<Clip> l = load(c);
        for (int i = 0; i < l.size(); i++) if (l.get(i).id.equals(id)) { l.remove(i); break; }
        saveAll(c, l);
    }

    public static void clear(Context c) { saveAll(c, new ArrayList<>()); }

    public static Uri uriOf(Clip k) {
        return k.uri.startsWith("content://") ? Uri.parse(k.uri) : Uri.fromFile(new File(k.uri));
    }
}
