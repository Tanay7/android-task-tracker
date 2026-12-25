package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ContentProvider;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowActivity;
import org.robolectric.shadows.ShadowDialog;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.AttachmentProvider;
import io.github.tanay7.tasks.system.TestFolder;

/** Attaching in the task editor: from files and the camera, shown as tiles, kept when saved. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
public class AttachmentEditorTest {

    private Context c;
    private Repo repo;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        new Prefs(c).raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    private static void settle() throws Exception {
        for (int i = 0; i < 3; i++) {
            AttachmentBox.waitForFiles();
            idle();
        }
    }

    private static View described(View v, String description) {
        if (v.getContentDescription() != null && description.contentEquals(v.getContentDescription()) && v.isShown()) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = described(g.getChildAt(i), description);
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Scrolls the editor so that {@code v} is near the top. */
    private static void scrollTo(View v) {
        int y = 0;
        View at = v;
        while (at.getParent() instanceof View && !(at.getParent() instanceof android.widget.ScrollView)) {
            y += at.getTop();
            at = (View) at.getParent();
        }
        y += at.getTop();
        if (at.getParent() instanceof android.widget.ScrollView) {
            ((android.widget.ScrollView) at.getParent()).scrollTo(0, Math.max(0, y - v.getResources().getDisplayMetrics().heightPixels / 3));
        }
        idle();
    }

    private static View tile(Activity a, String name) {
        return described(a.getWindow().getDecorView(), name);
    }

    private static byte[] jpeg() {
        Bitmap b = Bitmap.createBitmap(1200, 900, Bitmap.Config.ARGB_8888);
        b.eraseColor(Color.rgb(240, 150, 40));
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        b.compress(Bitmap.CompressFormat.JPEG, 90, out);
        return out.toByteArray();
    }

    /** Taps Attach and picks the n-th way (0 camera, 1 gallery, 2 any file); returns what was started. */
    private static ShadowActivity.IntentForResult pick(TaskActivity a, int which) {
        View add = tile(a, a.getString(R.string.add_attachment));
        assertNotNull(add);
        add.performClick();
        idle();
        AlertDialog d = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(d.isShowing());
        shadowOf(d).clickOnItem(which);
        idle();
        ShadowActivity.IntentForResult started = shadowOf(a).getNextStartedActivityForResult();
        assertNotNull(started);
        return started;
    }

    @Test
    public void aNewTaskKeepsItsAttachmentsWhenSaved() throws Exception {
        TestFolder folder = TestFolder.create("test.picked");
        folder.put("boarding pass.pdf", "%PDF-1.7 seat 14A".getBytes(StandardCharsets.UTF_8), 0);

        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_TITLE, "Flight to Lisbon");
        ActivityController<TaskActivity> ctl = Robolectric.buildActivity(TaskActivity.class, i).setup();
        TaskActivity a = ctl.get();
        idle();
        assertNull(tile(a, "boarding pass.pdf"));

        // any file
        ShadowActivity.IntentForResult files = pick(a, 2);
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, files.intent.getAction());
        assertTrue(files.intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false));
        shadowOf(a).receiveResult(files.intent, Activity.RESULT_OK, new Intent().setData(folder.doc("boarding pass.pdf")));
        settle();
        assertNotNull(tile(a, "boarding pass.pdf"));

        // a photo from the camera app, saved where the app said
        ShadowActivity.IntentForResult camera = pick(a, 0);
        assertEquals(MediaStore.ACTION_IMAGE_CAPTURE, camera.intent.getAction());
        Uri out = camera.intent.getParcelableExtra(MediaStore.EXTRA_OUTPUT);
        assertEquals(AttachmentProvider.AUTHORITY, out.getAuthority());
        ContentProvider provider = Robolectric.setupContentProvider(AttachmentProvider.class, AttachmentProvider.AUTHORITY);
        try (ParcelFileDescriptor pfd = provider.openFile(out, "w");
             FileOutputStream os = new FileOutputStream(pfd.getFileDescriptor())) {
            os.write(jpeg());
        }
        // turned while the camera was open
        ctl.recreate();
        idle();
        a = ctl.get();
        assertNotNull("kept across the turn", tile(a, "boarding pass.pdf"));
        shadowOf(a).receiveResult(camera.intent, Activity.RESULT_OK, new Intent());
        settle();
        List<String> names = new java.util.ArrayList<>();
        scrollTo(tile(a, "boarding pass.pdf"));
        ScreensTest.shot(a, "phone-new-task-attachments");

        // not saved yet: leaving asks first
        a.navigateBack();
        idle();
        AlertDialog ask = (AlertDialog) ShadowDialog.getLatestDialog();
        assertTrue(ask.isShowing());
        ask.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertTrue(a.isFinishing());

        Model.Task saved = null;
        for (Model.Task t : repo.tasks()) if (t.title.equals("Flight to Lisbon")) saved = t;
        assertNotNull(saved);
        assertEquals(2, saved.attachments);
        for (Model.Attachment at : repo.attachments(saved.id)) names.add(at.name);
        assertEquals("boarding pass.pdf", names.get(0));
        assertTrue(names.get(1), names.get(1).matches("Photo \\d{4}-\\d{2}-\\d{2} \\d{2}\\.\\d{2}\\.\\d{2}\\.jpg"));
        Model.Attachment photo = repo.attachments(saved.id).get(1);
        assertEquals("image/jpeg", photo.mime);
        assertTrue(Attachments.file(c, photo.file).isFile());
        String[] captures = new File(c.getCacheDir(), "capture").list();
        assertEquals("the camera's copy is gone", 0, captures == null ? 0 : captures.length);
    }

    @Test
    public void discardingANewTaskDeletesWhatWasAttached() throws Exception {
        TestFolder folder = TestFolder.create("test.discard");
        folder.put("note.txt", "hello".getBytes(StandardCharsets.UTF_8), 0);
        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_TITLE, "Draft");
        TaskActivity a = Robolectric.buildActivity(TaskActivity.class, i).setup().get();
        idle();
        ShadowActivity.IntentForResult files = pick(a, 2);
        shadowOf(a).receiveResult(files.intent, Activity.RESULT_OK, new Intent().setData(folder.doc("note.txt")));
        settle();
        assertEquals(1, Attachments.dir(c).list().length);
        a.navigateBack();
        idle();
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
        idle();
        assertTrue(a.isFinishing());
        assertEquals(0, Attachments.dir(c).list().length);
        assertEquals(0, repo.tasks().size());
    }

    @Test
    public void aSavedTasksAttachmentsShowAndCanBeRemoved() throws Exception {
        Model.Task t = new Model.Task();
        t.title = "Renew passport";
        t.statusId = repo.todoStatus();
        repo.save(t, Collections.emptyList());
        File src = new File(c.getCacheDir(), "p.jpg");
        Files.write(src.toPath(), jpeg());
        Model.Attachment photo = Attachments.importFile(c, src, "passport photo.jpg", "image/jpeg");
        photo.taskId = t.id;
        repo.addAttachment(photo);
        File form = new File(c.getCacheDir(), "f.pdf");
        Files.write(form.toPath(), "%PDF form".getBytes(StandardCharsets.UTF_8));
        Model.Attachment pdf = Attachments.importFile(c, form, "application form.pdf", "application/pdf");
        pdf.taskId = t.id;
        repo.addAttachment(pdf);

        Intent i = new Intent(c, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, t.id);
        TaskActivity a = Robolectric.buildActivity(TaskActivity.class, i).setup().get();
        settle();
        assertNotNull(tile(a, "passport photo.jpg"));
        assertNotNull(tile(a, "application form.pdf"));
        scrollTo(tile(a, "application form.pdf"));
        ScreensTest.shot(a, "phone-editor-attachments");

        // a file opens in another app, read only
        tile(a, "application form.pdf").performClick();
        Intent view = shadowOf(a).getNextStartedActivity();
        assertEquals(Intent.ACTION_VIEW, view.getAction());
        assertEquals("application/pdf", view.getType());
        assertTrue((view.getFlags() & Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0);
        assertFalse((view.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0);

        // a photo opens in the viewer
        tile(a, "passport photo.jpg").performClick();
        settle();
        android.app.Dialog viewer = ShadowDialog.getLatestDialog();
        assertTrue(viewer.isShowing());
        ScreensTest.shot(viewer.getWindow().getDecorView(), "phone-attachment-viewer");
        View remove = described(viewer.getWindow().getDecorView(), a.getString(R.string.attachment_remove));
        assertNotNull(remove);
        remove.performClick();
        idle();
        ((AlertDialog) ShadowDialog.getLatestDialog()).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        idle();
        assertFalse(viewer.isShowing());
        assertNull(tile(a, "passport photo.jpg"));
        assertEquals(1, repo.attachments(t.id).size());
        assertFalse(Attachments.file(c, photo.file).exists());
    }

    @Test
    public void otherAppsCanOnlyReadAttachments() throws Exception {
        File src = new File(c.getCacheDir(), "n.txt");
        Files.write(src.toPath(), "list".getBytes(StandardCharsets.UTF_8));
        Model.Attachment a = Attachments.importFile(c, src, "packing list.txt", "text/plain");
        ContentProvider p = Robolectric.setupContentProvider(AttachmentProvider.class, AttachmentProvider.AUTHORITY);
        Uri uri = AttachmentProvider.uri(a);
        try (ParcelFileDescriptor pfd = p.openFile(uri, "r");
             FileInputStream in = new FileInputStream(pfd.getFileDescriptor())) {
            byte[] buf = new byte[16];
            assertEquals(4, in.read(buf));
            assertEquals("list", new String(buf, 0, 4, StandardCharsets.UTF_8));
        }
        try (Cursor cur = p.query(uri, null, null, null, null)) {
            assertTrue(cur.moveToFirst());
            assertEquals("packing list.txt", cur.getString(cur.getColumnIndex(OpenableColumns.DISPLAY_NAME)));
            assertEquals(4, cur.getLong(cur.getColumnIndex(OpenableColumns.SIZE)));
        }
        try {
            p.openFile(uri, "w");
            fail();
        } catch (SecurityException expected) {
            // read only
        }
        for (String bad : new String[]{"../databases/tasks.db", "..", "shared_prefs"}) {
            Uri sneaky = new Uri.Builder().scheme("content").authority(AttachmentProvider.AUTHORITY)
                    .appendPath("a").appendPath(bad).appendPath("x").build();
            try {
                p.openFile(sneaky, "r");
                fail(bad);
            } catch (java.io.FileNotFoundException expected) {
                // not a file the app attached
            }
        }
        Uri notACapture = new Uri.Builder().scheme("content").authority(AttachmentProvider.AUTHORITY)
                .appendPath("capture").appendPath("../../files/attachments/" + a.file).build();
        try {
            p.openFile(notACapture, "w");
            fail();
        } catch (java.io.FileNotFoundException expected) {
            // only photos being taken can be written
        }
    }

    /** A drawing on a note: drawn, turned, undone, saved, shown on the Notes page, deleted for good with the note. */
    @Test
    public void aDrawingOnANote() throws Exception {
        ActivityController<NoteActivity> n = Robolectric.buildActivity(NoteActivity.class, new Intent(c, NoteActivity.class)
                .putExtra(NoteActivity.EXTRA_DRAW, true)).setup();
        idle();
        ShadowActivity.IntentForResult asked = shadowOf(n.get()).getNextStartedActivityForResult();
        assertEquals(DrawActivity.class.getName(), asked.intent.getComponent().getClassName());

        ActivityController<DrawActivity> d = Robolectric.buildActivity(DrawActivity.class).setup();
        idle();
        View sheet = null;
        for (View v = d.get().content; sheet == null; ) sheet = ((ViewGroup) v).getChildAt(0);
        line(sheet, 0.3f, 0.3f, 0.7f, 0.6f);
        line(sheet, 0.3f, 0.6f, 0.7f, 0.3f);
        line(sheet, 0.5f, 0.2f, 0.5f, 0.21f);
        described(d.get().getWindow().getDecorView(), c.getString(R.string.undo)).performClick();
        d.recreate();
        idle();
        ScreensTest.shot(d.get(), "phone-draw");
        described(d.get().getWindow().getDecorView(), c.getString(R.string.save)).performClick();
        assertTrue(d.get().isFinishing());
        Intent result = shadowOf(d.get()).getResultIntent();
        assertNotNull(DrawActivity.result(c, result));

        n.get().onActivityResult(asked.requestCode, Activity.RESULT_OK, result);
        settle();
        Model.Note note = repo.notes().all().get(0);
        assertEquals(1, note.files.size());
        Model.Attachment a = note.files.get(0);
        assertTrue(a.name, a.name.startsWith("Drawing "));
        Bitmap b = android.graphics.BitmapFactory.decodeFile(Attachments.file(c, a.file).getPath());
        assertEquals(1200, b.getWidth());
        assertTrue("drawn in the middle", Color.red(b.getPixel(600, 900)) < 100);
        assertTrue("white elsewhere", Color.red(b.getPixel(60, 60)) > 240);
        n.get().finish();
        n.pause().stop().destroy();
        assertEquals("kept: it has a drawing", 1, repo.notes().all().size());
        assertEquals("not counted for a task", 0, repo.attachments(0).size());

        // in both kinds of backup, and gone with the note
        assertTrue(repo.attachmentFiles().contains(a.file));
        repo.notes().delete(note.id);
        assertTrue(Attachments.file(c, a.file).isFile());
        repo.emptyTrash();
        assertFalse(Attachments.file(c, a.file).exists());
        assertTrue(repo.attachmentFiles().isEmpty());
    }

    private static void line(View v, float x1, float y1, float x2, float y2) {
        long t = android.os.SystemClock.uptimeMillis();
        int w = v.getWidth(), h = v.getHeight();
        // the sheet is in the middle, as big as fits
        float s = Math.min(w / 1200f, h / 2000f), left = (w - 1200 * s) / 2, top = (h - 2000 * s) / 2;
        for (int i = 0; i <= 10; i++) {
            int action = i == 0 ? android.view.MotionEvent.ACTION_DOWN : i == 10 ? android.view.MotionEvent.ACTION_UP : android.view.MotionEvent.ACTION_MOVE;
            float x = left + 1200 * s * (x1 + (x2 - x1) * i / 10), y = top + 2000 * s * (y1 + (y2 - y1) * i / 10);
            android.view.MotionEvent e = android.view.MotionEvent.obtain(t, t + i * 10, action, x, y, 0);
            v.dispatchTouchEvent(e);
            e.recycle();
        }
        idle();
    }
}
