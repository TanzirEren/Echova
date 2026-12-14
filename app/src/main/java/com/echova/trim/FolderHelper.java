package com.echova.trim;

import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.provider.DocumentsContract;
import android.webkit.MimeTypeMap;

import androidx.documentfile.provider.DocumentFile;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

/** Creates output files in the folder the user picked (Storage Access Framework) or in an app folder. */
public final class FolderHelper {
    private FolderHelper() {}

    public static class Out {
        public OutputStream stream;
        public String location;   // content uri string or absolute path (what ClipStore saves)
        public String fileName;
    }

    private static DocumentFile pickedDir(Context c) {
        String s = new Prefs(c).folder();
        if (s.isEmpty()) return null;
        try {
            DocumentFile d = DocumentFile.fromTreeUri(c, Uri.parse(s));
            if (d != null && d.exists() && d.canWrite()) return d;
        } catch (Exception ignored) { }
        return null;
    }

    public static File defaultDir(Context c) {
        File base = c.getExternalFilesDir(Environment.DIRECTORY_MUSIC);
        if (base == null) base = c.getFilesDir();
        File d = new File(base, "Echova");
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        return d;
    }

    public static boolean usingPicked(Context c) { return pickedDir(c) != null; }

    public static String label(Context c) {
        DocumentFile d = pickedDir(c);
        if (d != null && d.getName() != null) return d.getName();
        return "Default (Android/data/" + c.getPackageName() + ")";
    }

    public static Out create(Context c, String base, String ext) throws IOException {
        Out o = new Out();
        DocumentFile dir = pickedDir(c);
        if (dir != null) {
            String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime == null) mime = "audio/x-wav";
            DocumentFile f = dir.createFile(mime, base + "." + ext);
            if (f == null) throw new IOException("Cannot create a file in the selected folder.");
            o.stream = c.getContentResolver().openOutputStream(f.getUri());
            if (o.stream == null) throw new IOException("Cannot write to the selected folder.");
            o.location = f.getUri().toString();
            o.fileName = f.getName() == null ? base + "." + ext : f.getName();
            return o;
        }
        File d = defaultDir(c);
        File f = new File(d, base + "." + ext);
        int n = 2;
        while (f.exists()) f = new File(d, base + "_" + (n++) + "." + ext);
        o.stream = new FileOutputStream(f);
        o.location = f.getAbsolutePath();
        o.fileName = f.getName();
        return o;
    }

    public static void delete(Context c, String location) {
        try {
            if (location.startsWith("content://")) DocumentsContract.deleteDocument(c.getContentResolver(), Uri.parse(location));
            else //noinspection ResultOfMethodCallIgnored
                new File(location).delete();
        } catch (Exception ignored) { }
    }

    /** Renames the real file when possible. Returns the (possibly new) location. */
    public static String rename(Context c, String location, String newBase, String ext) {
        try {
            if (location.startsWith("content://")) {
                Uri n = DocumentsContract.renameDocument(c.getContentResolver(), Uri.parse(location), newBase + "." + ext);
                return n != null ? n.toString() : location;
            }
            File f = new File(location);
            File g = new File(f.getParentFile(), newBase + "." + ext);
            if (!g.exists() && f.renameTo(g)) return g.getAbsolutePath();
        } catch (Exception ignored) { }
        return location;
    }
}
