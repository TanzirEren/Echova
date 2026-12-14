package com.echova.trim;

import android.content.Context;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Downloads a direct media link, or finds the video inside a Pinterest pin page and downloads it. */
public final class UrlFetcher {
    private UrlFetcher() {}

    public interface Cb {
        void progress(String msg);
        boolean cancelled();
    }

    private static final String UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36";
    private static final long MAX_BYTES = 200L * 1024 * 1024;

    public static File fetch(Context ctx, String url, Cb cb) throws IOException {
        cb.progress("Connecting…");
        HttpURLConnection con = open(url, null);
        String type = con.getContentType() == null ? "" : con.getContentType().toLowerCase(Locale.US);
        if (isMedia(type, url)) return save(ctx, con, cb);

        String html = readText(con, 4_000_000);
        con.disconnect();
        String media = findMedia(html);
        if (media == null) {
            throw new IOException("No video found at this link. Make sure the pin is a public video.");
        }
        cb.progress("Video found. Downloading…");
        return save(ctx, open(media, url), cb);
    }

    private static boolean isMedia(String type, String url) {
        if (type.startsWith("video/") || type.startsWith("audio/") || type.contains("octet-stream")) return true;
        String u = url.toLowerCase(Locale.US);
        int q = u.indexOf('?');
        if (q > 0) u = u.substring(0, q);
        return u.matches(".*\\.(mp4|m4a|mp3|wav|ogg|aac|webm|mov|mkv|3gp|flac)$");
    }

    private static HttpURLConnection open(String url, String referer) throws IOException {
        String cur = url;
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection con = (HttpURLConnection) new URL(cur).openConnection();
            con.setInstanceFollowRedirects(false);
            con.setConnectTimeout(15000);
            con.setReadTimeout(25000);
            con.setRequestProperty("User-Agent", UA);
            con.setRequestProperty("Accept-Language", "en-US,en;q=0.9");
            if (referer != null) con.setRequestProperty("Referer", referer);
            int code = con.getResponseCode();
            if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                String loc = con.getHeaderField("Location");
                con.disconnect();
                if (loc == null) throw new IOException("Bad redirect from server.");
                cur = new URL(new URL(cur), loc).toString();
                continue;
            }
            if (code >= 400) {
                con.disconnect();
                throw new IOException("Server returned error " + code + ".");
            }
            return con;
        }
        throw new IOException("Too many redirects.");
    }

    private static String readText(HttpURLConnection con, int max) throws IOException {
        try (InputStream in = new BufferedInputStream(con.getInputStream())) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0 && bo.size() < max) bo.write(buf, 0, n);
            return bo.toString("UTF-8");
        }
    }

    static String findMedia(String html) {
        String h = html.replace("\\u002F", "/").replace("\\/", "/").replace("&amp;", "&");
        List<String> found = new ArrayList<>();
        Matcher m = Pattern.compile("property=\"og:video(?::secure_url|:url)?\"\\s+content=\"([^\"]+)\"").matcher(h);
        while (m.find()) found.add(m.group(1));
        m = Pattern.compile("https?://[^\"'\\s<>\\\\]+?\\.mp4[^\"'\\s<>\\\\]*").matcher(h);
        while (m.find()) found.add(m.group());
        String best = null;
        for (String u : found) {
            if (!u.contains(".mp4")) continue;
            if (u.contains("720p")) return u;
            if (best == null) best = u;
        }
        return best;
    }

    private static File save(Context ctx, HttpURLConnection con, Cb cb) throws IOException {
        File f = new File(Utils.cacheDir(ctx), "src_" + System.currentTimeMillis());
        long total = con.getContentLengthLong();
        long done = 0;
        int lastPct = -1;
        try (InputStream in = new BufferedInputStream(con.getInputStream());
             FileOutputStream os = new FileOutputStream(f)) {
            byte[] buf = new byte[32768];
            int n;
            while ((n = in.read(buf)) > 0) {
                if (cb.cancelled()) { os.close(); //noinspection ResultOfMethodCallIgnored
                    f.delete(); throw new IOException("Cancelled."); }
                os.write(buf, 0, n);
                done += n;
                if (done > MAX_BYTES) { os.close(); //noinspection ResultOfMethodCallIgnored
                    f.delete(); throw new IOException("File is too large (limit 200 MB)."); }
                if (total > 0) {
                    int pct = (int) (100 * done / total);
                    if (pct != lastPct) { lastPct = pct; cb.progress("Downloading… " + pct + "%"); }
                }
            }
        } finally {
            con.disconnect();
        }
        if (f.length() == 0) throw new IOException("Downloaded file is empty.");
        return f;
    }
}
