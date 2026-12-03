package io.github.tanay7.tasks.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.function.BooleanSupplier;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.shadows.ShadowDialog;
import org.robolectric.shadows.ShadowToast;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Backup;
import io.github.tanay7.tasks.data.Crypto;
import io.github.tanay7.tasks.data.DbBackup;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.TestFolder;

/** Restore backup: the folder's latest backup offered to a new phone, password-protected backups, other files. */
@RunWith(RobolectricTestRunner.class)
public class RestoreTest {

    private Context c;
    private Repo repo;
    private Prefs prefs;

    @Before
    public void setUp() {
        Repo.reset();
        c = RuntimeEnvironment.getApplication();
        repo = Repo.get(c);
        prefs = new Prefs(c);
        prefs.raw().edit().clear().commit();
    }

    @After
    public void tearDown() {
        Repo.reset();
    }

    private static void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }

    /** Waits (up to 20 s: a password takes a moment on a busy machine) until {@code done} is true. */
    private static void waitFor(String what, BooleanSupplier done) throws InterruptedException {
        for (int i = 0; i < 400; i++) {
            idle();
            if (done.getAsBoolean()) return;
            Thread.sleep(50);
        }
        throw new AssertionError("waited in vain for " + what);
    }

    private static AlertDialog dialogTitled(int title) {
        Dialog d = ShadowDialog.getLatestDialog();
        if (!(d instanceof AlertDialog) || !d.isShowing()) return null;
        CharSequence t = shadowOf((AlertDialog) d).getTitle();
        return t != null && t.toString().equals(RuntimeEnvironment.getApplication().getString(title)) ? (AlertDialog) d : null;
    }

    private static EditText field(View v) {
        if (v instanceof EditText) return (EditText) v;
        if (v instanceof ViewGroup) {
            for (int i = 0; i < ((ViewGroup) v).getChildCount(); i++) {
                EditText e = field(((ViewGroup) v).getChildAt(i));
                if (e != null) return e;
            }
        }
        return null;
    }

    /** A phone with the samples, backed up; then a "new phone" with nothing. Returns the backup. */
    private byte[] backupThenStartOver(int[] tasks) throws Exception {
        repo.addSamples();
        prefs.theme(Prefs.THEME_WALNUT);
        tasks[0] = repo.tasks().size();
        byte[] data = DbBackup.export(c, repo, prefs);
        repo.deleteEverything();
        prefs.raw().edit().clear().commit();
        return data;
    }

    private TestFolder folderWith(String authority, String name, byte[] data) {
        TestFolder folder = TestFolder.create(authority);
        folder.put("tasks-backup-2026-11-01_090000.db", new byte[]{1, 2, 3}, 0);
        folder.put(name, data, 0);
        c.getContentResolver().takePersistableUriPermission(folder.tree(),
                Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        prefs.backupFolder(folder.tree().toString());
        return folder;
    }

    @Test
    public void aNewPhone_isOfferedTheLatestBackup_andGetsEverythingBack() throws Exception {
        int[] n = new int[1];
        byte[] data = backupThenStartOver(n);
        TestFolder folder = folderWith("test.offer", "tasks-backup-2026-12-03_080000.db", data);
        assertTrue(repo.tasks().isEmpty());

        RestoreActivity a = Robolectric.buildActivity(RestoreActivity.class,
                new Intent(c, RestoreActivity.class).putExtra(RestoreActivity.EXTRA_OFFER, true)).setup().get();
        waitFor("the latest backup offered", () -> dialogTitled(R.string.restore_latest_q) != null);
        dialogTitled(R.string.restore_latest_q).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("the restore", () -> dialogTitled(R.string.restore_done) != null);

        assertEquals(n[0], repo.tasks().size());
        assertEquals("the settings came back", Prefs.THEME_WALNUT, prefs.theme());
        assertEquals("the folder it came from stays the backup folder", folder.tree().toString(), prefs.backupFolder());
        assertTrue(folder.deleted.isEmpty());
        a.finish();
    }

    @Test
    public void aPasswordProtectedBackup_asksForItsPassword() throws Exception {
        int[] n = new int[1];
        byte[] data = backupThenStartOver(n);
        folderWith("test.locked", "tasks-backup-2026-12-03_080000.db.enc", Crypto.encrypt(data, "right password"));

        Robolectric.buildActivity(RestoreActivity.class,
                new Intent(c, RestoreActivity.class).putExtra(RestoreActivity.EXTRA_OFFER, true)).setup();
        waitFor("the latest backup offered", () -> dialogTitled(R.string.restore_latest_q) != null);
        dialogTitled(R.string.restore_latest_q).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("the password asked for", () -> dialogTitled(R.string.restore_backup) != null);

        AlertDialog ask = dialogTitled(R.string.restore_backup);
        EditText pw = field(ask.getWindow().getDecorView());
        assertNotNull(pw);
        pw.setText("wrong password");
        ask.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("the wrong password noticed", () -> c.getString(R.string.wrong_backup_password).equals(ShadowToast.getTextOfLatestToast()));
        assertTrue("nothing changed", repo.tasks().isEmpty());

        Robolectric.buildActivity(RestoreActivity.class,
                new Intent(c, RestoreActivity.class).putExtra(RestoreActivity.EXTRA_OFFER, true)).setup();
        waitFor("offered again", () -> dialogTitled(R.string.restore_latest_q) != null);
        dialogTitled(R.string.restore_latest_q).getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("the password asked for", () -> dialogTitled(R.string.restore_backup) != null);
        ask = dialogTitled(R.string.restore_backup);
        field(ask.getWindow().getDecorView()).setText("right password");
        ask.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        waitFor("the restore", () -> dialogTitled(R.string.restore_done) != null);
        assertEquals(n[0], repo.tasks().size());
    }

    @Test
    public void aReadableBackup_fromAnyFile() throws Exception {
        repo.addSamples();
        int n = repo.tasks().size();
        prefs.compact(true);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Backup.write(repo, prefs, out);
        repo.deleteEverything();
        prefs.compact(false);

        RestoreActivity a = Robolectric.buildActivity(RestoreActivity.class).setup().get();
        a.restoreBytes(out.toByteArray(), null, null);
        waitFor("the restore", () -> dialogTitled(R.string.restore_done) != null);
        assertEquals(n, repo.tasks().size());
        assertTrue(prefs.compact());
    }

    @Test
    public void notABackup_saysSo_andChangesNothing() throws Exception {
        repo.addSamples();
        int n = repo.tasks().size();
        RestoreActivity a = Robolectric.buildActivity(RestoreActivity.class).setup().get();
        a.restoreBytes("hello, not a backup".getBytes(StandardCharsets.UTF_8), null, null);
        waitFor("the message", () -> c.getString(R.string.not_a_backup).equals(ShadowToast.getTextOfLatestToast()));
        assertEquals(n, repo.tasks().size());
    }

    @Test
    public void remindersOfTheReplacedTasks_areCancelled_andTheBackupsScheduled() throws Exception {
        repo.addSamples();
        Model.Task t = repo.tasks().get(0);
        byte[] backup = DbBackup.export(c, repo, prefs);
        t.remindAt = System.currentTimeMillis() + 3_600_000L;
        repo.save(t, Collections.emptyList());
        RestoreActivity a = Robolectric.buildActivity(RestoreActivity.class).setup().get();
        a.restoreBytes(backup, null, null);
        waitFor("the restore", () -> dialogTitled(R.string.restore_done) != null);
        assertEquals("the backup's version, without the reminder", 0, repo.task(t.id).remindAt);
    }
}
