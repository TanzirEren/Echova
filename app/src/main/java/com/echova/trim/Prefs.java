package com.echova.trim;

import android.content.Context;
import android.content.SharedPreferences;

public class Prefs {
    public static final String FOLDER = "folder", THEME = "theme", ENH_MODE = "enh_mode", STRENGTH = "strength",
            NORMALIZE = "normalize", FADE_IN = "fade_in", FADE_OUT = "fade_out", AUTOPLAY = "autoplay",
            LOOP = "loop", HAPTIC = "haptic", PREFIX = "prefix", MAX_MIN = "max_min", MONO = "mono",
            KEEP_ON = "keep_on", CONFIRM_DEL = "confirm_del", COUNTER = "counter";

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences("echova_prefs", Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() { return sp; }
    public String getStr(String k, String d) { return sp.getString(k, d); }
    public void putStr(String k, String v) { sp.edit().putString(k, v).apply(); }
    public int getInt(String k, int d) { return sp.getInt(k, d); }
    public void putInt(String k, int v) { sp.edit().putInt(k, v).apply(); }
    public boolean getBool(String k, boolean d) { return sp.getBoolean(k, d); }
    public void putBool(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }

    public String folder() { return getStr(FOLDER, ""); }
    public int theme() { return getInt(THEME, 0); }
    public int enhMode() { return getInt(ENH_MODE, 1); }
    public int strength() { return getInt(STRENGTH, 60); }
    public boolean normalize() { return getBool(NORMALIZE, true); }
    public int fadeIn() { return getInt(FADE_IN, 8); }
    public int fadeOut() { return getInt(FADE_OUT, 30); }
    public boolean autoplay() { return getBool(AUTOPLAY, true); }
    public boolean loop() { return getBool(LOOP, false); }
    public boolean haptic() { return getBool(HAPTIC, true); }
    public String prefix() { return getStr(PREFIX, "echova"); }
    public int maxMin() { return getInt(MAX_MIN, 6); }
    public boolean mono() { return getBool(MONO, false); }
    public boolean keepOn() { return getBool(KEEP_ON, true); }
    public boolean confirmDelete() { return getBool(CONFIRM_DEL, true); }

    public int nextCounter() {
        int n = getInt(COUNTER, 1);
        putInt(COUNTER, n + 1);
        return n;
    }
}
