package io.github.tanay7.tasks.system;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;

/**
 * Hands attached files to other apps (to open or share them) and gives the camera app a file
 * to save a new photo in. Not exported: an app can only read a file it was given in an intent,
 * attached files only for reading.
 *
 * <ul>
 *   <li>{@code content://…attachments/a/<file>/<name>}: an attached file, read only.</li>
 *   <li>{@code content://…attachments/capture/<file>}: a photo being taken, in the cache.</li>
 *   <li>{@code content://…attachments/export/<file>}: a PDF or table made to be shared, read only.</li>
 * </ul>
 */
public final class AttachmentProvider extends ContentProvider {

    public static final String AUTHORITY = "io.github.tanay7.tasks.attachments";
    private static final String FILES = "a", CAPTURE = "capture", EXPORT = "export";

    /** The address other apps can read an attachment at. */
    public static Uri uri(Model.Attachment a) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(FILES).appendPath(a.file)
                .appendPath(a.name.isEmpty() ? a.file : a.name).build();
    }

    /** A new, empty place for the camera app to save a photo in, and its address. */
    public static File newCapture(Context c) {
        File dir = new File(c.getCacheDir(), CAPTURE);
        if (!dir.isDirectory()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return new File(dir, "capture-" + UUID.randomUUID() + ".jpg");
    }

    public static Uri captureUri(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(CAPTURE).appendPath(f.getName()).build();
    }

    /** The photo file for a capture name kept across rotation, or null for one the app didn't make. */
    public static File capture(Context c, String name) {
        if (name == null || !name.matches("capture-[0-9a-f-]{36}\\.jpg")) return null;
        return new File(new File(c.getCacheDir(), CAPTURE), name);
    }

    /** Deletes photos the camera app was given but that were never added (older than {@code minAgeMs}). */
    public static void cleanupCaptures(Context c, long minAgeMs) {
        cleanup(new File(c.getCacheDir(), CAPTURE), minAgeMs);
    }

    private static void cleanup(File dir, long minAgeMs) {
        File[] files = dir.listFiles();
        if (files == null) return;
        long now = System.currentTimeMillis();
        for (File f : files) if (now - f.lastModified() >= minAgeMs) //noinspection ResultOfMethodCallIgnored
            f.delete();
    }

    /** A place for a file made to be shared. */
    public static File newExport(Context c, String name) {
        File dir = new File(c.getCacheDir(), EXPORT);
        if (!dir.isDirectory()) //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        return new File(dir, name);
    }

    public static Uri exportUri(File f) {
        return new Uri.Builder().scheme("content").authority(AUTHORITY).appendPath(EXPORT).appendPath(f.getName()).build();
    }

    private static File export(Context c, String name) {
        // a name only, never a way to another folder
        return name.contains("/") || name.contains("\\") || name.startsWith(".") ? null : new File(new File(c.getCacheDir(), EXPORT), name);
    }

    /** Deletes shared files older than {@code minAgeMs}: whoever got them has a copy by then. */
    public static void cleanupExports(Context c, long minAgeMs) {
        cleanup(new File(c.getCacheDir(), EXPORT), minAgeMs);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    /** The file an address stands for, or null. */
    private File fileFor(Uri uri) {
        Context c = getContext();
        List<String> parts = uri.getPathSegments();
        if (c == null || parts.size() < 2) return null;
        if (FILES.equals(parts.get(0)) && parts.size() == 3) return Attachments.file(c, parts.get(1));
        if (CAPTURE.equals(parts.get(0)) && parts.size() == 2) return capture(c, parts.get(1));
        if (EXPORT.equals(parts.get(0)) && parts.size() == 2) return export(c, parts.get(1));
        return null;
    }

    private static boolean isCapture(Uri uri) {
        return CAPTURE.equals(uri.getPathSegments().isEmpty() ? null : uri.getPathSegments().get(0));
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File f = fileFor(uri);
        if (f == null) throw new FileNotFoundException(uri.toString());
        boolean write = mode.contains("w") || mode.contains("a");
        if (write && !isCapture(uri)) throw new SecurityException("Attachments are read only");
        if (!write && !f.isFile()) throw new FileNotFoundException(uri.toString());
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.parseMode(mode));
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        File f = fileFor(uri);
        if (f == null) return null;
        String[] cols = projection != null ? projection : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor out = new MatrixCursor(cols, 1);
        Object[] row = new Object[cols.length];
        for (int i = 0; i < cols.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(cols[i])) row[i] = uri.getLastPathSegment();
            else if (OpenableColumns.SIZE.equals(cols[i])) row[i] = f.length();
        }
        out.addRow(row);
        return out;
    }

    @Override
    public String getType(Uri uri) {
        String name = uri.getLastPathSegment();
        int dot = name == null ? -1 : name.lastIndexOf('.');
        String type = dot < 0 ? null
                : MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot + 1).toLowerCase(Locale.ROOT));
        return type != null ? type : "application/octet-stream";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }
}
