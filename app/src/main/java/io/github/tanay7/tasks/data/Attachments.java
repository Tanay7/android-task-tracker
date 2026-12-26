package io.github.tanay7.tasks.data;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * The files attached to tasks: copies the app keeps in its own storage ("files/attachments"),
 * so they stay when the original is moved or deleted, and go into backups. Photos are made
 * smaller (at most {@link #MAX_SIDE} pixels on the long side) and turned upright.
 */
public final class Attachments {

    /** Longest side of a photo kept: sharp on any phone or tablet, about 0.5 MB. */
    static final int MAX_SIDE = 2048;
    /** Biggest file that can be attached. */
    public static final long MAX_FILE = 25L * 1024 * 1024;

    private Attachments() {}

    /** Thrown for a file over {@link #MAX_FILE}. */
    public static final class TooLarge extends IOException {
    }

    public static File dir(Context c) {
        File d = new File(c.getFilesDir(), "attachments");
        if (!d.isDirectory()) //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        return d;
    }

    /** Names the app made: letters, digits, '-', '_' and '.', never a path. */
    public static boolean safeName(String name) {
        return name != null && name.matches("[A-Za-z0-9._-]{1,100}") && !name.startsWith(".");
    }

    /** The attachment's file, or null for a name that isn't one the app makes. */
    public static File file(Context c, String name) {
        return safeName(name) ? new File(dir(c), name) : null;
    }

    static void delete(Context c, String name) {
        File f = file(c, name);
        if (f != null && f.exists()) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** A new file of the app's own, such as a drawing. */
    static Model.Attachment write(Context c, String name, String mime, byte[] data) throws IOException {
        Model.Attachment a = new Model.Attachment();
        a.name = name;
        a.mime = mime;
        a.file = UUID.randomUUID() + extension(name);
        Files.write(new File(dir(c), a.file).toPath(), data);
        a.size = data.length;
        a.added = System.currentTimeMillis();
        return a;
    }

    /** A copy of an attached file under a new name (for a duplicated task), or null. */
    static String copy(Context c, String name) {
        File from = file(c, name);
        if (from == null || !from.isFile()) return null;
        String to = UUID.randomUUID() + extension(name);
        try {
            Files.copy(from.toPath(), new File(dir(c), to).toPath());
            return to;
        } catch (IOException e) {
            return null;
        }
    }

    private static String extension(String name) {
        int dot = name.lastIndexOf('.');
        String ext = dot >= 0 ? name.substring(dot).toLowerCase(Locale.ROOT) : "";
        return ext.matches("\\.[a-z0-9]{1,8}") ? ext : "";
    }

    /**
     * Copies a picked photo or file into the app (a photo made smaller and upright) and returns
     * the attachment to add (without its task). Slow: call on a background thread.
     */
    public static Model.Attachment importUri(Context c, Uri uri) throws IOException {
        ContentResolver cr = c.getContentResolver();
        String name = displayName(c, uri), mime = cr.getType(uri);
        File tmp = new File(c.getCacheDir(), "import-" + UUID.randomUUID());
        try {
            try (InputStream in = cr.openInputStream(uri); OutputStream out = new FileOutputStream(tmp)) {
                if (in == null) throw new IOException("Cannot open the file");
                byte[] buf = new byte[16384];
                long total = 0;
                int n;
                while ((n = in.read(buf)) > 0) {
                    total += n;
                    if (total > MAX_FILE) throw new TooLarge();
                    out.write(buf, 0, n);
                }
            }
            return importFile(c, tmp, name, mime);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
    }

    /** The name a picked file has in the app it came from, or null. */
    public static String displayName(Context c, Uri uri) {
        try (Cursor cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) return cur.getString(0);
        } catch (RuntimeException ignored) {
            // a provider without names
        }
        return null;
    }

    /** {@link #importUri} of a file already on the device (a photo just taken). */
    public static Model.Attachment importFile(Context c, File src, String name, String mime) throws IOException {
        if (src.length() > MAX_FILE) throw new TooLarge();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(src.getPath(), bounds);
        String sniffed = bounds.outMimeType;
        Model.Attachment a = new Model.Attachment();
        boolean photo = sniffed != null && bounds.outWidth > 0 && (sniffed.equals("image/jpeg") || sniffed.equals("image/png")
                || sniffed.equals("image/webp") || sniffed.equals("image/heif") || sniffed.equals("image/heic"));
        if (photo) {
            Bitmap b = decodeSmaller(src, bounds, MAX_SIDE);
            if (b != null) {
                b = upright(b, src);
                boolean png = b.hasAlpha() && "image/png".equals(sniffed);
                a.file = UUID.randomUUID() + (png ? ".png" : ".jpg");
                a.mime = png ? "image/png" : "image/jpeg";
                try (OutputStream out = new FileOutputStream(new File(dir(c), a.file))) {
                    b.compress(png ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 88, out);
                }
                b.recycle();
                String base = name != null ? stripExtension(name) : "photo";
                a.name = base + (png ? ".png" : ".jpg");
            }
        }
        if (a.file.isEmpty()) {
            // any other file, as it is
            if (mime == null || mime.isEmpty() || mime.equals("application/octet-stream")) {
                String guess = sniffed != null ? sniffed : name != null
                        ? MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension(name).replace(".", "")) : null;
                mime = guess != null ? guess : "application/octet-stream";
            }
            a.mime = mime;
            a.name = name != null ? name : "file" + extensionFor(mime);
            a.file = UUID.randomUUID() + (name != null ? extension(name) : extensionFor(mime));
            Files.copy(src.toPath(), new File(dir(c), a.file).toPath());
        }
        a.name = a.name.replace('/', '_').trim();
        if (a.name.length() > 120) a.name = a.name.substring(0, 120);
        a.size = new File(dir(c), a.file).length();
        a.added = System.currentTimeMillis();
        return a;
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String extensionFor(String mime) {
        String ext = mime == null ? null : MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        return ext != null && ext.matches("[a-z0-9]{1,8}") ? "." + ext : "";
    }

    /** Decodes at most about {@code side} pixels on the long side (never the whole photo at once). */
    private static Bitmap decodeSmaller(File src, BitmapFactory.Options bounds, int side) {
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeFile(src.getPath(), o);
        if (b == null) return null;
        int longest = Math.max(b.getWidth(), b.getHeight());
        if (longest <= side) return b;
        float f = side / (float) longest;
        Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * f)), Math.max(1, Math.round(b.getHeight() * f)), true);
        if (s != b) b.recycle();
        return s;
    }

    /** Turns a photo the way the camera says it was held. */
    private static Bitmap upright(Bitmap b, File src) {
        int degrees = 0;
        try {
            switch (new ExifInterface(src.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                case ExifInterface.ORIENTATION_ROTATE_90: degrees = 90; break;
                case ExifInterface.ORIENTATION_ROTATE_180: degrees = 180; break;
                case ExifInterface.ORIENTATION_ROTATE_270: degrees = 270; break;
                default: break;
            }
        } catch (IOException | RuntimeException ignored) {
            // no orientation
        }
        if (degrees == 0) return b;
        Matrix m = new Matrix();
        m.postRotate(degrees);
        Bitmap r = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
        if (r != b) b.recycle();
        return r;
    }

    /** A small version of a photo for the editor (about {@code px} on the short side), or null. */
    public static Bitmap thumbnail(Context c, Model.Attachment a, int px) {
        File f = file(c, a.file);
        if (f == null || !f.isFile()) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), bounds);
        if (bounds.outWidth <= 0) return null;
        int sample = 1;
        while (Math.min(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getPath(), o);
    }

    /**
     * Deletes files no attachment refers to (left by a restore, or an editor closed while a file
     * was being added) that are older than {@code minAgeMs}. Safe on any thread.
     */
    public static int cleanup(Context c, Repo repo, long minAgeMs) {
        Set<String> used = repo.attachmentFiles();
        File[] files = dir(c).listFiles();
        int n = 0;
        if (files == null) return 0;
        long now = System.currentTimeMillis();
        for (File f : files) {
            if (used.contains(f.getName()) || now - f.lastModified() < minAgeMs) continue;
            if (f.delete()) n++;
        }
        return n;
    }
}
