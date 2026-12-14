package com.echova.trim;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.view.HapticFeedbackConstants;
import android.view.View;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Utils {
    private Utils() {}

    public static String fmt(long ms) {
        if (ms < 0) ms = 0;
        long m = ms / 60000;
        long s = (ms / 1000) % 60;
        long t = (ms % 1000) / 10;
        return String.format(Locale.US, "%d:%02d.%02d", m, s, t);
    }

    public static String sizeStr(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.US, "%.1f KB", b / 1024.0);
        return String.format(Locale.US, "%.1f MB", b / 1048576.0);
    }

    public static String clean(String n) {
        if (n == null) return "";
        n = n.replaceAll("[\\\\/:*?\"<>|\\n\\r\\t]", "_").trim();
        if (n.length() > 60) n = n.substring(0, 60).trim();
        return n;
    }

    public static String firstUrl(String t) {
        if (t == null) return null;
        Matcher m = Pattern.compile("https?://[^\\s]+").matcher(t);
        return m.find() ? m.group() : null;
    }

    public static File cacheDir(Context c) {
        File d = new File(c.getCacheDir(), "imports");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static void deleteOld(Context c) {
        File[] fs = cacheDir(c).listFiles();
        if (fs != null) for (File f : fs) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    public static long cacheSize(Context c) {
        long n = 0;
        File[] fs = cacheDir(c).listFiles();
        if (fs != null) for (File f : fs) n += f.length();
        return n;
    }

    public static String displayName(Context c, Uri u) {
        String name = null;
        try (Cursor cur = c.getContentResolver().query(u, null, null, null, null)) {
            if (cur != null && cur.moveToFirst()) {
                int i = cur.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (i >= 0) name = cur.getString(i);
            }
        } catch (Exception ignored) { }
        if (name == null) name = u.getLastPathSegment();
        return name == null ? "audio" : name;
    }

    public static File copyToCache(Context c, Uri u) throws IOException {
        File out = new File(cacheDir(c), "src_" + System.currentTimeMillis());
        try (InputStream in = c.getContentResolver().openInputStream(u);
             FileOutputStream os = new FileOutputStream(out)) {
            if (in == null) throw new IOException("Cannot open this file");
            byte[] buf = new byte[64 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) os.write(buf, 0, n);
        }
        return out;
    }

    public static void tick(Context c, View v) {
        if (new Prefs(c).haptic() && v != null) v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
}
