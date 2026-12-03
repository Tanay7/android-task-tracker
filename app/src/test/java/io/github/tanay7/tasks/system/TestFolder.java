package io.github.tanay7.tasks.system;

import static org.robolectric.Shadows.shadowOf;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.robolectric.Robolectric;

/**
 * A backup folder in memory, as a document tree: files are made, written, read, listed and
 * deleted as through the system's file picker. Document ids are the file names.
 */
public final class TestFolder extends ContentProvider {

    public final Map<String, byte[]> files = new LinkedHashMap<>();
    public final Map<String, Long> modified = new LinkedHashMap<>();
    public final List<String> deleted = new ArrayList<>();
    /** Files with this in their name can't be made. */
    public String refuse;
    /** Writing fails after this many bytes (to leave a half-written file), or -1. */
    public int failAfter = -1;
    private String authority;

    /** A new folder; its tree URI is {@link #tree}. */
    public static TestFolder create(String authority) {
        TestFolder f = Robolectric.setupContentProvider(TestFolder.class, authority);
        f.authority = authority;
        return f;
    }

    public Uri tree() {
        return DocumentsContract.buildTreeDocumentUri(authority, "root");
    }

    public Uri doc(String name) {
        return DocumentsContract.buildDocumentUriUsingTree(tree(), name);
    }

    /** Puts a file in the folder (as if saved there earlier). */
    public void put(String name, byte[] data, long lastModified) {
        files.put(name, data);
        modified.put(name, lastModified);
        readable(name);
    }

    private void readable(String name) {
        shadowOf(getContext().getContentResolver()).registerInputStreamSupplier(doc(name),
                () -> new ByteArrayInputStream(files.containsKey(name) ? files.get(name) : new byte[0]));
    }

    @Override
    public Bundle call(String method, String arg, Bundle extras) {
        if ("android:deleteDocument".equals(method)) {
            Uri uri = extras.getParcelable("uri");
            String name = DocumentsContract.getDocumentId(uri);
            deleted.add(name);
            files.remove(name);
            modified.remove(name);
            return new Bundle();
        }
        if ("android:createDocument".equals(method)) {
            final String name = extras.getString("_display_name");
            if (refuse != null && name.contains(refuse)) return new Bundle();
            files.put(name, new byte[0]);
            modified.put(name, System.currentTimeMillis());
            Uri doc = doc(name);
            shadowOf(getContext().getContentResolver()).registerOutputStreamSupplier(doc, () -> new OutputStream() {
                final ByteArrayOutputStream buf = new ByteArrayOutputStream();

                @Override
                public void write(int b) throws IOException {
                    write(new byte[]{(byte) b}, 0, 1);
                }

                @Override
                public void write(byte[] b, int off, int len) throws IOException {
                    if (failAfter >= 0 && buf.size() + len > failAfter) {
                        buf.write(b, off, Math.max(0, failAfter - buf.size()));
                        files.put(name, buf.toByteArray());
                        throw new IOException("No space left on device");
                    }
                    buf.write(b, off, len);
                }

                @Override
                public void close() {
                    if (files.containsKey(name)) files.put(name, buf.toByteArray());
                }
            });
            readable(name);
            Bundle out = new Bundle();
            out.putParcelable("uri", doc);
            return out;
        }
        return null;
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri u, String[] p, String s, String[] a, String o) {
        MatrixCursor c = new MatrixCursor(p);
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            Object[] row = new Object[p.length];
            for (int i = 0; i < p.length; i++) {
                switch (p[i]) {
                    case DocumentsContract.Document.COLUMN_DOCUMENT_ID:
                    case DocumentsContract.Document.COLUMN_DISPLAY_NAME:
                        row[i] = f.getKey();
                        break;
                    case DocumentsContract.Document.COLUMN_SIZE:
                        row[i] = (long) f.getValue().length;
                        break;
                    case DocumentsContract.Document.COLUMN_LAST_MODIFIED:
                        row[i] = modified.get(f.getKey());
                        break;
                    default:
                        break;
                }
            }
            c.addRow(row);
        }
        return c;
    }

    @Override
    public String getType(Uri u) {
        return null;
    }

    @Override
    public Uri insert(Uri u, ContentValues v) {
        return null;
    }

    @Override
    public int delete(Uri u, String s, String[] a) {
        return 0;
    }

    @Override
    public int update(Uri u, ContentValues v, String s, String[] a) {
        return 0;
    }
}
