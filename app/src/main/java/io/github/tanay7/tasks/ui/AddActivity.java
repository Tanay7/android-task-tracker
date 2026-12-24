package io.github.tanay7.tasks.ui;

import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.Formatter;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.system.AttachmentProvider;
import io.github.tanay7.tasks.system.Lock;

/**
 * Quick add over whatever is on the screen, without opening the app: from another app's Share, the
 * menu on selected text, the Quick Settings tile, the widget's + and the app icon's shortcut. A
 * shared text becomes the title (and notes), shared files its attachments.
 */
public class AddActivity extends BaseActivity implements QuickAdd.Host {

    public static final String EXTRA_TODAY = "today";
    static final int MAX_FILES = 20;
    private static final int LONG_LINE = 140;
    private static final ExecutorService IMPORT = Executors.newSingleThreadExecutor();

    private QuickAdd.Defaults defaults;
    private QuickAdd quick;
    /** Files copied so far that belong to no task yet. */
    private final List<Model.Attachment> files = new ArrayList<>();
    private int importing;
    /** The task the files go to, once it is added. */
    private long target;
    private boolean closed;
    private Intent details;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new ColorDrawable(0));
        Intent i = getIntent();
        defaults = read(i);
        // read here: the permission to read them ends with this screen
        copy(streams(i));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // with the app lock, only after unlocking: it shows projects and tags
        if (quick == null && !isFinishing() && !Lock.needsUnlock(prefs)) {
            quick = QuickAdd.show(this, repo, defaults, this);
            showFiles();
        }
    }

    // ---------------------------------------------------------------- what was shared

    static QuickAdd.Defaults read(Intent i) {
        String action = i.getAction();
        CharSequence text = null, subject = null;
        if (Intent.ACTION_PROCESS_TEXT.equals(action)) {
            text = i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT);
        } else if (Intent.ACTION_SEND.equals(action) || Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            // some apps send a list of texts here: getCharSequenceExtra gives null for those
            text = i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            subject = i.getCharSequenceExtra(Intent.EXTRA_SUBJECT);
            if (subject == null) subject = i.getCharSequenceExtra(Intent.EXTRA_TITLE);
        }
        QuickAdd.Defaults d = fromText(subject == null ? "" : subject.toString(), text == null ? "" : text.toString());
        if (i.getBooleanExtra(EXTRA_TODAY, false)) d.due = LocalDate.now().toEpochDay();
        return d;
    }

    /** A title, and notes when there is more than that. A list keeps its lines: one task for each. */
    static QuickAdd.Defaults fromText(String subject, String text) {
        QuickAdd.Defaults d = new QuickAdd.Defaults();
        subject = subject.trim().replaceAll("\\s+", " ");
        text = text.trim();
        if (!subject.isEmpty()) {
            d.text = cut(subject);
            if (!text.equals(subject)) d.notes = text;
            d.plain = true;
            return d;
        }
        String[] lines = text.split("\\R");
        int bullets = 0, filled = 0;
        for (String l : lines) {
            if (l.trim().isEmpty()) continue;
            filled++;
            if (l.trim().matches("(?s)(?:[-*•–·◦▪☐☑✓]|\\d{1,3}[.)]|\\[[ xX]?])\\s.*")) bullets++;
        }
        if (filled > 1 && bullets * 2 >= filled) {
            d.text = text;
        } else if (filled > 1 || text.length() > LONG_LINE) {
            d.text = cut(lines[0].trim());
            d.notes = text;
            d.plain = true;
        } else {
            d.text = text;
            d.plain = text.matches("https?://\\S+");
        }
        return d;
    }

    private static String cut(String s) {
        if (s.length() <= LONG_LINE) return s;
        int space = s.lastIndexOf(' ', LONG_LINE);
        return s.substring(0, space > LONG_LINE / 2 ? space : LONG_LINE) + "…";
    }

    /** The shared files: only another app's, never a path or this app's own (it would hand out what is private). */
    static List<Uri> streams(Intent i) {
        List<Uri> all = new ArrayList<>(), out = new ArrayList<>();
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            all.add(i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class));
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())) {
            List<Uri> many = i.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri.class);
            if (many != null) all.addAll(many);
        }
        for (Uri u : all) {
            if (u != null && ContentResolver.SCHEME_CONTENT.equals(u.getScheme()) && u.getAuthority() != null
                    && !u.getAuthority().contains(AttachmentProvider.AUTHORITY) && out.size() < MAX_FILES) out.add(u);
        }
        return out;
    }

    // ---------------------------------------------------------------- files

    private void copy(List<Uri> uris) {
        importing = uris.size();
        final Context app = getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        for (Uri uri : uris) {
            IMPORT.execute(() -> {
                String name = null, problem = null;
                Model.Attachment a = null;
                try {
                    name = Attachments.displayName(app, uri);
                    a = Attachments.importUri(app, uri);
                } catch (Attachments.TooLarge e) {
                    problem = app.getString(R.string.attachment_too_large, name != null ? name : "?",
                            Formatter.formatShortFileSize(app, Attachments.MAX_FILE));
                } catch (IOException | RuntimeException e) {
                    problem = app.getString(R.string.attachment_failed, name != null ? name : "?");
                }
                final Model.Attachment done = a;
                final String why = problem;
                ui.post(() -> copied(done, why));
            });
        }
    }

    private void copied(Model.Attachment a, String problem) {
        importing--;
        if (problem != null) Ui.toast(getApplicationContext(), problem);
        if (a != null) {
            if (target > 0) attach(a);
            else files.add(a);
        }
        if (closed || isDestroyed()) end();
        else showFiles();
    }

    private void attach(Model.Attachment a) {
        a.taskId = target;
        repo.addAttachment(a);
    }

    private void showFiles() {
        if (quick == null) return;
        StringBuilder b = new StringBuilder();
        for (Model.Attachment a : files) b.append(b.length() > 0 ? ", " : "").append(a.name);
        if (importing > 0) b.append(b.length() > 0 ? ", " : "").append(getString(R.string.attaching));
        quick.files(b.toString());
    }

    // ---------------------------------------------------------------- the dialog

    @Override
    public void saved(Model.Task t) {
        if (target > 0) return;
        target = t.id;
        for (Model.Attachment a : files) attach(a);
        files.clear();
    }

    @Override
    public void added(List<Long> ids, String message) {
        Ui.toast(getApplicationContext(), message);
    }

    @Override
    public void closed(Intent details) {
        closed = true;
        this.details = details;
        end();
    }

    /** Leaves once every file is copied (their permission ends with this screen). */
    private void end() {
        if (importing > 0) return;
        if (details != null && !isDestroyed()) {
            startActivity(details.putExtra(TaskActivity.EXTRA_ATTACHMENTS, TaskActivity.attachmentsJson(files).toString())
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            for (Model.Attachment a : files) //noinspection ResultOfMethodCallIgnored
                Attachments.file(this, a.file).delete();
        }
        files.clear();
        finish();
    }

    @Override
    protected void onDestroy() {
        if (quick != null && quick.showing()) quick.dialog.dismiss();
        super.onDestroy();
    }

    /** For tests: waits for the copies to end. */
    static void awaitImports() throws Exception {
        IMPORT.submit(() -> { }).get();
    }
}
