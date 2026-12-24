package io.github.tanay7.tasks.ui;

import android.Manifest;
import android.app.AlarmManager;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.Formatter;
import android.util.LruCache;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Attachments;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.system.AttachmentProvider;

/**
 * Adds or edits a task. Nothing is saved until Save (subtask ticks, the timer and attachments of a
 * saved task are saved at once; a new task's attachments are kept with it when it is saved).
 */
public class TaskActivity extends BaseActivity {

    public static final String EXTRA_ID = "id", EXTRA_TITLE = "title", EXTRA_DUE = "due", EXTRA_TIME = "time",
            EXTRA_PRIORITY = "priority", EXTRA_PROJECT = "project", EXTRA_STATUS = "status", EXTRA_TAGS = "tags",
            EXTRA_REPEAT = "repeat", EXTRA_NOTES = "notes", EXTRA_ATTACHMENTS = "attachments";
    private static final int REQ_NOTIFY = 41, REQ_CAMERA = 42, REQ_PHOTOS = 43, REQ_FILES = 44;
    /** Copies files in, one at a time; small pictures are made on their own thread. */
    private static final ExecutorService IMPORT = Executors.newSingleThreadExecutor(), THUMBS = Executors.newSingleThreadExecutor();
    private static final LruCache<String, Bitmap> THUMB_CACHE = new LruCache<String, Bitmap>(16 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap b) {
            return b.getAllocationByteCount();
        }
    };

    private Model.Task t;
    private List<Model.Subtask> subs = new ArrayList<>();
    /** The task's attachments; those with no id belong to a new task and are added when it is saved. */
    private List<Model.Attachment> atts = new ArrayList<>();
    /** The photo the camera app is taking (its file name in the cache). */
    private String capture;
    private int importing;
    private boolean discarded;
    private String initial;
    private boolean isNew;

    private EditText titleField, notesField;
    private LinearLayout statusBox, priorityBox, detailsBox, subsBox, attsBox, timeBox, activityBox;
    private final Handler ticker = new Handler(Looper.getMainLooper());
    private TextView clock;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        long id = getIntent().getLongExtra(EXTRA_ID, 0);
        if (state != null && state.getString("task") != null) {
            fromJson(state.getString("task"));
            initial = state.getString("initial");
            isNew = t.id == 0;
            capture = state.getString("capture");
            if (t.id > 0) atts = repo.attachments(t.id);
        } else if (id > 0) {
            t = repo.task(id);
            if (t == null || t.deleted != 0) {
                Ui.toast(this, getString(R.string.task_gone));
                finish();
                return;
            }
            subs = repo.subtasks(id);
            atts = repo.attachments(id);
            initial = json();
        } else {
            isNew = true;
            Intent i = getIntent();
            t = new Model.Task();
            t.title = i.getStringExtra(EXTRA_TITLE) != null ? i.getStringExtra(EXTRA_TITLE) : "";
            long status = i.getLongExtra(EXTRA_STATUS, 0);
            t.statusId = status > 0 ? status : repo.todoStatus();
            t.due = i.getLongExtra(EXTRA_DUE, Model.NO_DATE);
            t.dueTime = i.getIntExtra(EXTRA_TIME, Model.NO_TIME);
            int p = i.getIntExtra(EXTRA_PRIORITY, -1);
            t.priority = p >= 0 ? p : prefs.defaultPriority();
            t.projectId = i.getLongExtra(EXTRA_PROJECT, 0);
            long[] tags = i.getLongArrayExtra(EXTRA_TAGS);
            if (tags != null) for (long tag : tags) t.tagIds.add(tag);
            t.repeat = i.getStringExtra(EXTRA_REPEAT) != null ? i.getStringExtra(EXTRA_REPEAT) : "";
            t.notes = i.getStringExtra(EXTRA_NOTES) != null ? i.getStringExtra(EXTRA_NOTES) : "";
            if (i.getStringExtra(EXTRA_ATTACHMENTS) != null) {
                try {
                    readAttachments(new JSONArray(i.getStringExtra(EXTRA_ATTACHMENTS)));
                } catch (JSONException ignored) {
                    // without them
                }
            }
            initial = json();
        }
        build();
        interceptBack(true, this::leave);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (t == null) return;
        readFields();
        out.putString("task", json());
        out.putString("initial", initial);
        out.putString("capture", capture);
    }

    @Override
    protected void onDestroy() {
        ticker.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---------------------------------------------------------------- layout

    private void build() {
        LinearLayout c = screen(getString(isNew ? R.string.new_task : R.string.edit_task));
        if (!isNew) {
            action(R.drawable.ic_copy, R.string.duplicate, this::duplicate);
            action(R.drawable.ic_share, R.string.share, this::share);
            action(R.drawable.ic_delete, R.string.delete, this::delete);
        }
        action(R.drawable.ic_bookmark, R.string.templates, this::templates);
        action(R.drawable.ic_check, R.string.save, this::save);

        titleField = Kit.field(this);
        titleField.setHint(R.string.task_title_hint);
        titleField.setTextSize(20);
        titleField.setTypeface(Typo.medium());
        titleField.setText(t.title);
        titleField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        titleField.setMaxLines(4);
        c.addView(titleField, Kit.lp(Kit.MATCH, Kit.WRAP));
        if (isNew && t.title.isEmpty()) titleField.requestFocus();

        c.addView(Kit.label(this, getString(R.string.status)));
        statusBox = Kit.column(this);
        c.addView(statusBox);
        c.addView(Kit.label(this, getString(R.string.priority)));
        priorityBox = Kit.column(this);
        c.addView(priorityBox);

        c.addView(Kit.label(this, getString(R.string.details)));
        detailsBox = Kit.card(this);
        detailsBox.setPadding(Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4));
        c.addView(detailsBox, Kit.lp(Kit.MATCH, Kit.WRAP));

        c.addView(Kit.label(this, getString(R.string.subtasks)));
        subsBox = Kit.card(this);
        subsBox.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        c.addView(subsBox, Kit.lp(Kit.MATCH, Kit.WRAP));

        c.addView(Kit.label(this, getString(R.string.attachments)));
        attsBox = Kit.card(this);
        attsBox.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        c.addView(attsBox, Kit.lp(Kit.MATCH, Kit.WRAP));

        c.addView(Kit.label(this, getString(R.string.notes)));
        notesField = Kit.field(this);
        notesField.setHint(R.string.notes_hint);
        notesField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        notesField.setMinLines(3);
        notesField.setGravity(Gravity.TOP | Gravity.START);
        notesField.setText(t.notes);
        c.addView(notesField, Kit.lp(Kit.MATCH, Kit.WRAP));

        c.addView(Kit.label(this, getString(R.string.time_tracking)));
        timeBox = Kit.card(this);
        c.addView(timeBox, Kit.lp(Kit.MATCH, Kit.WRAP));

        if (!isNew) {
            c.addView(Kit.label(this, getString(R.string.activity)));
            activityBox = Kit.card(this);
            c.addView(activityBox, Kit.lp(Kit.MATCH, Kit.WRAP));
        }

        TextView save = Kit.button(this, getString(R.string.save), 0, v -> save());
        LinearLayout.LayoutParams sl = Kit.lp(Kit.MATCH, Ui.dp(this, 52));
        sl.topMargin = Ui.dp(this, 20);
        c.addView(save, sl);
        fillAll();
    }

    private void fillAll() {
        fillStatus();
        fillPriority();
        fillDetails();
        fillSubtasks();
        fillAttachments();
        fillTime();
        fillActivity();
    }

    private void fillStatus() {
        statusBox.removeAllViews();
        FlowLayout f = Kit.flow(this);
        for (Model.Status s : repo.statuses()) {
            f.addView(Kit.colorChip(this, s.name, s.color, s.id == t.statusId, v -> {
                t.statusId = s.id;
                fillStatus();
            }));
        }
        statusBox.addView(f);
    }

    private void fillPriority() {
        priorityBox.removeAllViews();
        FlowLayout f = Kit.flow(this);
        for (int p = Model.P_NONE; p <= Model.P_URGENT; p++) {
            final int pr = p;
            TextView chip = Kit.chip(this, Ui.priority(this, p), p == t.priority, v -> {
                t.priority = pr;
                fillPriority();
            });
            if (p > 0) {
                android.graphics.drawable.Drawable d = getDrawable(R.drawable.ic_flag).mutate();
                int s = Ui.dp(this, 16);
                d.setBounds(0, 0, s, s);
                d.setTint(Ui.priorityColor(this, p));
                chip.setCompoundDrawablesRelative(d, null, null, null);
                chip.setCompoundDrawablePadding(Ui.dp(this, 4));
                chip.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 14), 0);
            }
            f.addView(chip);
        }
        priorityBox.addView(f);
    }

    private LinearLayout detailRow(int icon, String label, String value, boolean set, View.OnClickListener l, Runnable clear) {
        LinearLayout row = Kit.row(this);
        row.setMinimumHeight(Ui.dp(this, 56));
        row.setPadding(Ui.dp(this, 10), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 6));
        row.addView(Kit.glyph(this, icon, getColor(set ? R.color.primary : R.color.text3), 36));
        row.addView(Kit.hspace(this, 12));
        LinearLayout texts = Kit.column(this);
        texts.addView(Kit.single(Kit.text(this, label, 12, R.color.text3)));
        texts.addView(Kit.lines(Kit.text(this, value, 16, set ? R.color.text : R.color.text3), 2));
        row.addView(texts, Kit.weight(1));
        if (set && clear != null) {
            ImageButton x = Kit.iconButton(this, R.drawable.ic_close, R.string.clear, v -> {
                clear.run();
                fillDetails();
            });
            x.setContentDescription(getString(R.string.clear_x, label));
            row.addView(x);
        }
        Kit.clickable(row, l);
        row.setContentDescription(label + ": " + value);
        return row;
    }

    private void fillDetails() {
        detailsBox.removeAllViews();
        detailsBox.addView(detailRow(R.drawable.ic_calendar, getString(R.string.due_date),
                t.hasDue() ? Ui.longDay(t.due) : getString(R.string.none), t.hasDue(),
                v -> Pickers.date(this, t.due, false, d -> {
                    t.due = d;
                    fillDetails();
                }), () -> {
                    t.due = Model.NO_DATE;
                    t.dueTime = Model.NO_TIME;
                }));
        if (t.hasDue()) {
            detailsBox.addView(detailRow(R.drawable.ic_timer, getString(R.string.time),
                    t.dueTime >= 0 ? Ui.time(this, t.dueTime) : getString(R.string.all_day), t.dueTime >= 0,
                    v -> Pickers.time(this, t.dueTime, m -> {
                        t.dueTime = m;
                        fillDetails();
                    }), () -> t.dueTime = Model.NO_TIME));
        }
        String remind;
        if (t.remindOffset >= 0) {
            int idx = -1;
            for (int i = 0; i < Pickers.OFFSETS.length; i++) if (Pickers.OFFSETS[i] == t.remindOffset) idx = i;
            remind = idx >= 0 ? getString(Pickers.OFFSET_NAMES[idx]) : getString(R.string.remind_n_before, t.remindOffset);
            if (t.hasDue()) remind += " · " + Ui.dateTime(this, repo.remindTime(t));
        } else if (t.remindAt > 0) {
            remind = Ui.dateTime(this, t.remindAt);
        } else {
            remind = getString(R.string.none);
        }
        detailsBox.addView(detailRow(R.drawable.ic_bell, getString(R.string.reminder), remind,
                t.remindOffset >= 0 || t.remindAt > 0, v -> Pickers.reminder(this, t, (offset, at) -> {
                    t.remindOffset = offset;
                    t.remindAt = at;
                    fillDetails();
                }), () -> {
                    t.remindOffset = Model.REMIND_ABSOLUTE;
                    t.remindAt = 0;
                }));
        detailsBox.addView(detailRow(R.drawable.ic_repeat, getString(R.string.repeat), Ui.repeat(this, t.repeat), t.repeats(),
                v -> Pickers.repeat(this, t.repeat, t.due, r -> {
                    t.repeat = r;
                    if (t.repeats() && !t.hasDue()) {
                        t.due = io.github.tanay7.tasks.data.Recurrence.firstOnOrAfter(r, LocalDate.now()).toEpochDay();
                    }
                    fillDetails();
                }), () -> t.repeat = ""));
        Model.Project p = repo.project(t.projectId);
        detailsBox.addView(detailRow(R.drawable.ic_folder, getString(R.string.project),
                p == null ? getString(R.string.no_project) : (p.emoji + " " + p.name).trim(), p != null,
                v -> Pickers.project(this, repo, t.projectId, id -> {
                    t.projectId = id;
                    fillDetails();
                }), () -> t.projectId = 0));
        StringBuilder tags = new StringBuilder();
        for (Long id : t.tagIds) {
            Model.Tag tag = repo.tag(id);
            if (tag == null) continue;
            if (tags.length() > 0) tags.append("  ");
            tags.append('#').append(tag.name);
        }
        detailsBox.addView(detailRow(R.drawable.ic_tag, getString(R.string.tags), tags.length() == 0 ? getString(R.string.none) : tags.toString(),
                tags.length() > 0, v -> Pickers.tags(this, repo, new LinkedHashSet<>(t.tagIds), set -> {
                    t.tagIds = new ArrayList<>(set);
                    fillDetails();
                }), () -> t.tagIds.clear()));
        StringBuilder deps = new StringBuilder();
        int notDone = 0;
        java.util.Map<Long, Integer> kinds = repo.kinds();
        for (Long id : t.dependsOn) {
            Model.Task d = repo.task(id);
            if (d == null || d.deleted != 0) continue;
            if (deps.length() > 0) deps.append(", ");
            deps.append(d.title);
            Integer k = kinds.get(d.statusId);
            if (k == null || !Model.isClosed(k)) notDone++;
        }
        String depsValue = deps.length() == 0 ? getString(R.string.nothing)
                : notDone > 0 ? getResources().getQuantityString(R.plurals.n_not_done, notDone, notDone) + " · " + deps
                : getString(R.string.all_done) + " · " + deps;
        detailsBox.addView(detailRow(R.drawable.ic_lock, getString(R.string.waiting_on), depsValue, deps.length() > 0,
                v -> Pickers.dependencies(this, repo, t.id, new LinkedHashSet<>(t.dependsOn), set -> {
                    t.dependsOn = new ArrayList<>(set);
                    fillDetails();
                }), () -> t.dependsOn.clear()));
        if (t.id > 0) {
            int waiting = repo.waitingOn(t.id).size();
            if (waiting > 0) {
                TextView w = Kit.text(this, getResources().getQuantityString(R.plurals.n_wait_on_this, waiting, waiting), 13, R.color.text2);
                w.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), Ui.dp(this, 8));
                detailsBox.addView(w);
            }
        }
        detailsBox.addView(detailRow(R.drawable.ic_today, getString(R.string.start_date),
                t.start != Model.NO_DATE ? Ui.longDay(t.start) : getString(R.string.none), t.start != Model.NO_DATE,
                v -> Pickers.date(this, t.start, false, d -> {
                    t.start = d;
                    fillDetails();
                }), () -> t.start = Model.NO_DATE));
        detailsBox.addView(detailRow(R.drawable.ic_timer, getString(R.string.estimate),
                t.estimate > 0 ? Ui.duration(this, t.estimate * 60L) : getString(R.string.none), t.estimate > 0,
                v -> Pickers.minutes(this, getString(R.string.estimate), t.estimate, m -> {
                    t.estimate = m;
                    fillDetails();
                    fillTime();
                }), () -> t.estimate = 0));
        detailsBox.addView(Kit.switchRow(this, getString(R.string.pin_task), getString(R.string.pin_task_sub), t.pinned,
                on -> t.pinned = on));
    }

    // ---------------------------------------------------------------- subtasks

    private void fillSubtasks() {
        subsBox.removeAllViews();
        int done = 0;
        for (Model.Subtask s : subs) if (s.done) done++;
        if (!subs.isEmpty()) {
            LinearLayout head = Kit.row(this);
            head.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), Ui.dp(this, 6));
            head.addView(ProgressView.of(this, done / (float) subs.size(), getColor(R.color.success), 6), Kit.weight(1));
            TextView n = Kit.bold(this, done + "/" + subs.size(), 13, R.color.text2);
            n.setPadding(Ui.dp(this, 10), 0, 0, 0);
            head.addView(n);
            subsBox.addView(head);
        }
        for (int i = 0; i < subs.size(); i++) {
            final Model.Subtask s = subs.get(i);
            final int index = i;
            LinearLayout row = Kit.row(this);
            row.setMinimumHeight(Ui.dp(this, 48));
            CheckBox cb = new CheckBox(this);
            cb.setChecked(s.done);
            cb.setButtonTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.success)));
            cb.setContentDescription(s.title);
            cb.setOnCheckedChangeListener((b, on) -> {
                s.done = on;
                if (!isNew && s.id > 0) {
                    repo.setSubtaskDone(s.id, on);
                    syncInitial();
                }
                fillSubtasks();
            });
            row.addView(cb);
            TextView title = Kit.text(this, s.title, 15, s.done ? R.color.text3 : R.color.text);
            if (s.done) title.setPaintFlags(title.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
            title.setPadding(Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8));
            title.setMinHeight(Ui.dp(this, 48));
            title.setGravity(Gravity.CENTER_VERTICAL);
            title.setOnClickListener(v -> Pickers.text(this, getString(R.string.edit_subtask), s.title, 0, false, txt -> {
                if (!txt.isEmpty()) s.title = txt;
                fillSubtasks();
            }));
            row.addView(title, Kit.weight(1));
            if (i > 0) {
                ImageButton up = Kit.iconButton(this, R.drawable.ic_expand, R.string.move_up, v -> {
                    Collections.swap(subs, index, index - 1);
                    fillSubtasks();
                });
                up.setRotation(180);
                up.setLayoutParams(Kit.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
                row.addView(up);
            }
            ImageButton del = Kit.iconButton(this, R.drawable.ic_close, R.string.remove_subtask, v -> {
                subs.remove(s);
                fillSubtasks();
            });
            del.setLayoutParams(Kit.lp(Ui.dp(this, 40), Ui.dp(this, 40)));
            row.addView(del);
            subsBox.addView(row);
        }
        LinearLayout add = Kit.row(this);
        add.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), 0, 0);
        EditText field = Kit.field(this);
        field.setHint(R.string.add_subtask_hint);
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        Runnable addIt = () -> {
            String txt = field.getText().toString().trim();
            if (txt.isEmpty()) return;
            // several at once: one per line or separated by ";"
            for (String part : txt.split("[;\\n]")) {
                if (part.trim().isEmpty()) continue;
                Model.Subtask s = new Model.Subtask();
                s.title = part.trim();
                subs.add(s);
            }
            fillSubtasks();
            EditText again = (EditText) ((LinearLayout) subsBox.getChildAt(subsBox.getChildCount() - 1)).getChildAt(0);
            again.requestFocus();
        };
        field.setOnEditorActionListener((v, id, ev) -> {
            addIt.run();
            return true;
        });
        add.addView(field, Kit.weight(1));
        ImageButton plus = Kit.iconButton(this, R.drawable.ic_add, R.string.add_subtask, v -> addIt.run());
        add.addView(plus);
        subsBox.addView(add);
    }

    // ---------------------------------------------------------------- attachments

    private void fillAttachments() {
        if (attsBox == null) return;
        attsBox.removeAllViews();
        if (atts.isEmpty() && importing == 0) {
            TextView hint = Kit.text(this, getString(R.string.attachments_empty), 13, R.color.text3);
            hint.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), Ui.dp(this, 10));
            attsBox.addView(hint);
        }
        FlowLayout grid = Kit.flow(this);
        int size = Ui.dp(this, 96);
        for (Model.Attachment a : atts) grid.addView(tile(a, size));
        for (int i = 0; i < importing; i++) {
            FrameLayout busy = tileFrame(size);
            TextView adding = Kit.text(this, getString(R.string.attaching), 13, R.color.text2);
            adding.setTextAlignment(View.TEXT_ALIGNMENT_GRAVITY);
            adding.setGravity(Gravity.CENTER);
            busy.addView(adding, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            grid.addView(busy);
        }
        FrameLayout add = tileFrame(size);
        LinearLayout inner = Kit.column(this);
        inner.setGravity(Gravity.CENTER);
        inner.addView(Kit.vector(this, R.drawable.ic_attach, getColor(R.color.primary), 26));
        TextView label = Kit.bold(this, getString(R.string.add_attachment), 13, R.color.primary);
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, Ui.dp(this, 6), 0, 0);
        inner.addView(label);
        add.addView(inner, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        add.setContentDescription(getString(R.string.add_attachment));
        add.setOnClickListener(v -> chooseSource());
        grid.addView(add);
        attsBox.addView(grid, Kit.lp(Kit.MATCH, Kit.WRAP));
    }

    /** A rounded, tappable square. */
    private FrameLayout tileFrame(int size) {
        FrameLayout f = new FrameLayout(this);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(getColor(R.color.surface2));
        bg.setCornerRadius(Ui.dp(this, 12));
        f.setBackground(bg);
        GradientDrawable mask = new GradientDrawable();
        mask.setColor(Color.WHITE);
        mask.setCornerRadius(Ui.dp(this, 12));
        f.setForeground(new RippleDrawable(ColorStateList.valueOf(getColor(R.color.ripple)), null, mask));
        f.setClipToOutline(true);
        f.setLayoutParams(new android.view.ViewGroup.LayoutParams(size, size));
        return f;
    }

    private View tile(final Model.Attachment a, int size) {
        FrameLayout f = tileFrame(size);
        f.setContentDescription(a.name);
        if (a.isImage()) {
            ImageView iv = new ImageView(this);
            iv.setScaleType(ImageView.ScaleType.CENTER);
            iv.setImageResource(R.drawable.ic_image);
            iv.setImageTintList(ColorStateList.valueOf(getColor(R.color.text3)));
            iv.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            f.addView(iv, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            loadThumb(iv, a, size);
            f.setOnClickListener(v -> view(a));
        } else {
            LinearLayout col = Kit.column(this);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.setPadding(Ui.dp(this, 8), Ui.dp(this, 12), Ui.dp(this, 8), Ui.dp(this, 8));
            col.addView(Kit.vector(this, R.drawable.ic_file, getColor(R.color.info), 28));
            TextView name = Kit.text(this, a.name, 12, R.color.text);
            name.setGravity(Gravity.CENTER);
            name.setMaxLines(2);
            name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
            name.setPadding(0, Ui.dp(this, 6), 0, 0);
            col.addView(name);
            TextView sz = Kit.text(this, Formatter.formatShortFileSize(this, a.size), 11, R.color.text3);
            sz.setGravity(Gravity.CENTER);
            col.addView(sz);
            f.addView(col, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
            f.setOnClickListener(v -> open(a, false));
        }
        f.setOnLongClickListener(v -> {
            menu(a);
            return true;
        });
        return f;
    }

    private void loadThumb(final ImageView iv, final Model.Attachment a, final int px) {
        final String key = a.file + "@" + px;
        Bitmap cached = THUMB_CACHE.get(key);
        if (cached != null) {
            showThumb(iv, cached);
            return;
        }
        iv.setTag(key);
        final Context app = getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        THUMBS.execute(() -> {
            Bitmap b = Attachments.thumbnail(app, a, px);
            if (b == null) return;
            THUMB_CACHE.put(key, b);
            ui.post(() -> {
                if (key.equals(iv.getTag())) showThumb(iv, b);
            });
        });
    }

    private static void showThumb(ImageView iv, Bitmap b) {
        iv.setImageTintList(null);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        iv.setImageBitmap(b);
    }

    private void chooseSource() {
        String[] items = {getString(R.string.take_photo), getString(R.string.choose_photos), getString(R.string.choose_files)};
        show(new AlertDialog.Builder(this).setTitle(R.string.attach_what).setItems(items, (d, which) -> {
            if (which == 0) takePhoto();
            else if (which == 1) {
                startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).putExtra(MediaStore.EXTRA_PICK_IMAGES_MAX, 20), REQ_PHOTOS);
            } else {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("*/*").putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true), REQ_FILES);
            }
        }).setNegativeButton(android.R.string.cancel, null));
    }

    private void takePhoto() {
        File f = AttachmentProvider.newCapture(this);
        capture = f.getName();
        Uri out = AttachmentProvider.captureUri(f);
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, out)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", out));
        startActivityForResult(i, REQ_CAMERA);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_CAMERA) {
            File photo = AttachmentProvider.capture(this, capture);
            capture = null;
            if (photo == null) return;
            if (resultCode == RESULT_OK && photo.length() > 0) {
                String name = "Photo " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss")) + ".jpg";
                attach(Collections.singletonList(null), photo, name);
            } else {
                //noinspection ResultOfMethodCallIgnored
                photo.delete();
            }
        } else if ((requestCode == REQ_PHOTOS || requestCode == REQ_FILES) && resultCode == RESULT_OK && data != null) {
            List<Uri> uris = new ArrayList<>();
            ClipData clip = data.getClipData();
            if (clip != null) for (int i = 0; i < clip.getItemCount(); i++) {
                if (clip.getItemAt(i).getUri() != null) uris.add(clip.getItemAt(i).getUri());
            }
            if (uris.isEmpty() && data.getData() != null) uris.add(data.getData());
            if (!uris.isEmpty()) attach(uris, null, null);
        }
    }

    /** Copies picked files (or the photo just taken) into the app on a background thread. */
    private void attach(List<Uri> uris, File photo, String photoName) {
        importing += uris.size();
        fillAttachments();
        final Context app = getApplicationContext();
        final Handler ui = new Handler(Looper.getMainLooper());
        IMPORT.execute(() -> {
            for (Uri uri : uris) {
                String name = uri != null ? Attachments.displayName(app, uri) : photoName;
                Model.Attachment a = null;
                String problem = null;
                try {
                    a = uri != null ? Attachments.importUri(app, uri) : Attachments.importFile(app, photo, photoName, "image/jpeg");
                } catch (Attachments.TooLarge e) {
                    problem = app.getString(R.string.attachment_too_large, name != null ? name : "?",
                            Formatter.formatShortFileSize(app, Attachments.MAX_FILE));
                } catch (IOException | RuntimeException e) {
                    problem = app.getString(R.string.attachment_failed, name != null ? name : "?");
                }
                final Model.Attachment done = a;
                final String why = problem;
                ui.post(() -> attached(done, why));
            }
            if (photo != null) //noinspection ResultOfMethodCallIgnored
                photo.delete();
        });
    }

    private void attached(Model.Attachment a, String problem) {
        importing = Math.max(0, importing - 1);
        if (problem != null) Ui.toast(getApplicationContext(), problem);
        if (a != null) {
            boolean open = !isDestroyed() && !discarded;
            if (t.id > 0) {
                // a saved task (or a new one saved meanwhile): kept at once
                a.taskId = t.id;
                repo.addAttachment(a);
            } else if (!open) {
                Attachments.file(this, a.file).delete();
                return;
            }
            if (open) atts.add(a);
        }
        if (!isDestroyed()) fillAttachments();
    }

    /** Shows a photo on its own, with what can be done with it. */
    private void view(final Model.Attachment a) {
        final Dialog d = new Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        ImageView iv = new ImageView(this);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        iv.setContentDescription(a.name);
        root.addView(iv, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        int side = Math.min(getResources().getDisplayMetrics().widthPixels, getResources().getDisplayMetrics().heightPixels);
        final Handler ui = new Handler(Looper.getMainLooper());
        final Context app = getApplicationContext();
        THUMBS.execute(() -> {
            Bitmap b = Attachments.thumbnail(app, a, side);
            ui.post(() -> {
                if (b != null) {
                    iv.setImageBitmap(b);
                } else if (d.isShowing()) {
                    // a picture Android can't show (or a missing file): another app may
                    d.dismiss();
                    if (Attachments.file(app, a.file) != null && Attachments.file(app, a.file).isFile()) open(a, false);
                    else Ui.toast(app, app.getString(R.string.attachment_missing));
                }
            });
        });

        LinearLayout top = Kit.row(this);
        top.setBackgroundColor(0x66000000);
        top.setPadding(Ui.dp(this, 4), Ui.dp(this, 4), Ui.dp(this, 16), Ui.dp(this, 4));
        ImageButton close = Kit.iconButton(this, R.drawable.ic_close, R.string.attachment_close, v -> d.dismiss());
        close.setImageTintList(ColorStateList.valueOf(Color.WHITE));
        top.addView(close);
        TextView name = Kit.white(this, a.name, 15, true, 1f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.MIDDLE);
        top.addView(name, Kit.weight(1));
        root.addView(top, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP, Gravity.TOP));

        LinearLayout bar = Kit.row(this);
        bar.setBackgroundColor(0x66000000);
        bar.setGravity(Gravity.CENTER);
        bar.setPadding(Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8), Ui.dp(this, 8));
        bar.addView(viewerButton(R.drawable.ic_forward, R.string.attachment_open, () -> open(a, true)), Kit.weight(1));
        bar.addView(viewerButton(R.drawable.ic_share, R.string.attachment_share, () -> share(a)), Kit.weight(1));
        bar.addView(viewerButton(R.drawable.ic_delete, R.string.attachment_remove, () -> remove(a, d)), Kit.weight(1));
        root.addView(bar, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP, Gravity.BOTTOM));

        root.setOnApplyWindowInsetsListener((v, in) -> {
            android.graphics.Insets bars = in.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            top.setPadding(Ui.dp(this, 4) + bars.left, Ui.dp(this, 4) + bars.top, Ui.dp(this, 16) + bars.right, Ui.dp(this, 4));
            bar.setPadding(Ui.dp(this, 8) + bars.left, Ui.dp(this, 8), Ui.dp(this, 8) + bars.right, Ui.dp(this, 8) + bars.bottom);
            return in;
        });
        d.setContentView(root);
        if (d.getWindow() != null) {
            d.getWindow().setLayout(Kit.MATCH, Kit.MATCH);
            d.getWindow().setDecorFitsSystemWindows(false);
        }
        d.show();
        Typo.apply(root);
    }

    private View viewerButton(int icon, int label, Runnable action) {
        LinearLayout b = Kit.column(this);
        b.setGravity(Gravity.CENTER);
        b.setMinimumHeight(Ui.dp(this, 56));
        b.setBackgroundResource(R.drawable.bg_drawer_item);
        b.addView(Kit.vector(this, icon, Color.WHITE, 22));
        TextView t = Kit.white(this, getString(label), 12, false, 0.9f);
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(0, Ui.dp(this, 4), 0, 0);
        b.addView(t);
        b.setContentDescription(getString(label));
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void menu(final Model.Attachment a) {
        String[] items = {getString(R.string.attachment_open), getString(R.string.attachment_share), getString(R.string.attachment_remove)};
        show(new AlertDialog.Builder(this).setTitle(a.name).setItems(items, (d, which) -> {
            if (which == 0) open(a, true);
            else if (which == 1) share(a);
            else remove(a, null);
        }));
    }

    /** Opens an attachment in another app (always asking which with {@code choose}). */
    private void open(Model.Attachment a, boolean choose) {
        Uri uri = AttachmentProvider.uri(a);
        Intent view = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, a.mime.isEmpty() ? "*/*" : a.mime)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        view.setClipData(ClipData.newRawUri(a.name, uri));
        startActivity(choose ? Intent.createChooser(view, a.name) : view);
    }

    private void share(Model.Attachment a) {
        Uri uri = AttachmentProvider.uri(a);
        Intent send = new Intent(Intent.ACTION_SEND).setType(a.mime.isEmpty() ? "application/octet-stream" : a.mime)
                .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(a.name, uri));
        startActivity(Intent.createChooser(send, getString(R.string.share)));
    }

    private void remove(final Model.Attachment a, final Dialog viewer) {
        Ui.confirm(this, getString(R.string.remove_attachment_q, a.name), getString(R.string.remove_attachment_msg),
                getString(R.string.attachment_remove), () -> {
                    if (a.id > 0) repo.deleteAttachment(a);
                    else Attachments.file(this, a.file).delete();
                    atts.remove(a);
                    if (viewer != null) viewer.dismiss();
                    fillAttachments();
                });
    }

    /** Waits until files being attached and small pictures being made are done (for tests). */
    static void waitForFiles() throws Exception {
        IMPORT.submit(() -> { }).get();
        THUMBS.submit(() -> { }).get();
    }

    /** Deletes the files picked for a new task that isn't kept. */
    private void discardPending() {
        discarded = true;
        for (Model.Attachment a : atts) if (a.id == 0) Attachments.file(this, a.file).delete();
    }

    // ---------------------------------------------------------------- time tracking

    private void fillTime() {
        timeBox.removeAllViews();
        ticker.removeCallbacksAndMessages(null);
        if (isNew) {
            timeBox.addView(Kit.text(this, getString(R.string.time_after_save), 14, R.color.text3));
            return;
        }
        LinearLayout row = Kit.row(this);
        LinearLayout texts = Kit.column(this);
        clock = Kit.bold(this, Ui.clock(t.spentNow(System.currentTimeMillis())), 26, R.color.text);
        clock.setFontFeatureSettings("tnum");
        texts.addView(clock);
        String sub = t.estimate > 0 ? getString(R.string.of_estimate, Ui.duration(this, t.estimate * 60L)) : getString(R.string.tracked);
        texts.addView(Kit.text(this, sub, 13, R.color.text3));
        row.addView(texts, Kit.weight(1));
        boolean running = t.timerStart > 0;
        TextView btn = Kit.button(this, getString(running ? R.string.stop : R.string.start), running ? 1 : 0, v -> {
            if (t.timerStart > 0) repo.stopTimer(t.id);
            else repo.startTimer(t.id);
            Model.Task fresh = repo.task(t.id);
            if (fresh != null) {
                t.timerStart = fresh.timerStart;
                t.spent = fresh.spent;
                if (fresh.statusId != t.statusId && t.statusId == initialStatus()) t.statusId = fresh.statusId;
            }
            syncInitial();
            fillStatus();
            fillTime();
            fillActivity();
        });
        android.graphics.drawable.Drawable d = getDrawable(running ? R.drawable.ic_pause : R.drawable.ic_play).mutate();
        int s = Ui.dp(this, 20);
        d.setBounds(0, 0, s, s);
        d.setTint(getColor(running ? R.color.primary : R.color.on_primary));
        btn.setCompoundDrawablesRelative(d, null, null, null);
        btn.setCompoundDrawablePadding(Ui.dp(this, 6));
        row.addView(btn);
        timeBox.addView(row);
        if (t.estimate > 0) {
            float f = t.spentNow(System.currentTimeMillis()) / 60f / t.estimate;
            View bar = ProgressView.of(this, f, getColor(f > 1 ? R.color.danger : R.color.primary), 6);
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = Ui.dp(this, 10);
            timeBox.addView(bar);
        }
        LinearLayout adjust = Kit.row(this);
        adjust.setPadding(0, Ui.dp(this, 10), 0, 0);
        adjust.addView(Kit.button(this, getString(R.string.focus), 2, v -> startActivity(FocusActivity.open(this, t.id))));
        adjust.addView(Kit.button(this, getString(R.string.add_time), 2, v -> Pickers.minutes(this, getString(R.string.add_time), 0, m -> {
            if (m <= 0) return;
            repo.addTime(t.id, m * 60L);
            refreshTimeFromDb();
        })));
        if (t.spent > 0) {
            adjust.addView(Kit.button(this, getString(R.string.remove_time), 2, v -> Pickers.minutes(this, getString(R.string.remove_time), 0, m -> {
                if (m <= 0) return;
                repo.addTime(t.id, -m * 60L);
                refreshTimeFromDb();
            })));
        }
        timeBox.addView(adjust);
        if (running) tick();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // the focus timer or a notification button may have started or stopped the timer meanwhile
        if (t == null || isNew || timeBox == null) return;
        Model.Task fresh = repo.task(t.id);
        if (fresh == null || (fresh.timerStart == t.timerStart && fresh.spent == t.spent)) return;
        t.timerStart = fresh.timerStart;
        t.spent = fresh.spent;
        if (fresh.statusId != t.statusId && t.statusId == initialStatus()) t.statusId = fresh.statusId;
        syncInitial();
        fillStatus();
        fillTime();
        fillActivity();
    }

    private long initialStatus() {
        try {
            return new JSONObject(initial).getLong("status");
        } catch (JSONException e) {
            return t.statusId;
        }
    }

    private void refreshTimeFromDb() {
        Model.Task fresh = repo.task(t.id);
        if (fresh != null) {
            t.spent = fresh.spent;
            t.timerStart = fresh.timerStart;
        }
        syncInitial();
        fillTime();
        fillActivity();
    }

    /**
     * Timer, tracked time and subtask ticks are saved at once, so they are not unsaved changes:
     * copies them into the saved state the editor compares with. The status the timer set too,
     * unless the status had been changed here before.
     */
    private void syncInitial() {
        try {
            JSONObject o = new JSONObject(initial);
            Model.Task saved = repo.task(t.id);
            if (saved != null) {
                o.put("spent", saved.spent).put("timer", saved.timerStart);
                if (o.getLong("status") != saved.statusId && t.statusId == saved.statusId) o.put("status", saved.statusId);
            }
            JSONArray sa = o.getJSONArray("subs");
            for (int i = 0; i < sa.length(); i++) {
                JSONObject so = sa.getJSONObject(i);
                for (Model.Subtask s : subs) if (s.id > 0 && s.id == so.getLong("id")) so.put("done", s.done);
            }
            initial = o.toString();
        } catch (JSONException ignored) {
            // compare with what there was
        }
    }

    private void tick() {
        if (clock != null && t.timerStart > 0) {
            clock.setText(Ui.clock(t.spentNow(System.currentTimeMillis())));
            ticker.postDelayed(this::tick, 1000);
        }
    }

    // ---------------------------------------------------------------- activity

    private void fillActivity() {
        if (activityBox == null) return;
        activityBox.removeAllViews();
        List<Model.Event> events = repo.events(t.id);
        int shown = 0;
        for (Model.Event e : events) {
            if (shown++ >= 30) break;
            String text;
            int icon;
            switch (e.kind) {
                case Model.Event.CREATED: text = getString(R.string.ev_created); icon = R.drawable.ic_add; break;
                case Model.Event.STATUS: text = getString(R.string.ev_status, e.value); icon = R.drawable.ic_board; break;
                case Model.Event.TIME: {
                    long sec = 0;
                    try { sec = Long.parseLong(e.value); } catch (NumberFormatException ignored) { }
                    text = sec >= 0 ? getString(R.string.ev_time, Ui.duration(this, sec)) : getString(R.string.ev_time_removed, Ui.duration(this, -sec));
                    icon = R.drawable.ic_timer;
                    break;
                }
                case Model.Event.RESTORED: text = getString(R.string.ev_restored); icon = R.drawable.ic_undo; break;
                case Model.Event.REPEATED: {
                    String day = e.value;
                    try { day = Ui.day(this, Long.parseLong(e.value)); } catch (NumberFormatException ignored) { }
                    text = getString(R.string.ev_repeated, day);
                    icon = R.drawable.ic_repeat;
                    break;
                }
                default: text = e.value; icon = R.drawable.ic_info; break;
            }
            LinearLayout row = Kit.listRow(this, Kit.glyph(this, icon, getColor(R.color.text2), 30), text, Ui.dateTime(this, e.at), null);
            row.setMinimumHeight(Ui.dp(this, 48));
            row.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
            activityBox.addView(row);
        }
        TextView meta = Kit.text(this, getString(R.string.created_updated, Ui.dateTime(this, t.created), Ui.ago(t.updated))
                + (t.completed > 0 ? "\n" + getString(R.string.completed_at, Ui.dateTime(this, t.completed)) : ""), 12, R.color.text3);
        meta.setPadding(0, Ui.dp(this, 8), 0, 0);
        activityBox.addView(meta);
    }

    // ---------------------------------------------------------------- actions

    private void readFields() {
        if (titleField != null) t.title = titleField.getText().toString().trim();
        if (notesField != null) t.notes = notesField.getText().toString().trim();
    }

    private boolean dirty() {
        readFields();
        return !json().equals(initial);
    }

    private void leave() {
        if (!dirty()) {
            finish();
            return;
        }
        show(new AlertDialog.Builder(this).setTitle(R.string.unsaved_title).setMessage(R.string.unsaved_msg)
                .setPositiveButton(R.string.save, (d, w) -> save())
                .setNegativeButton(R.string.discard, (d, w) -> {
                    discardPending();
                    finish();
                })
                .setNeutralButton(android.R.string.cancel, null));
    }

    private void save() {
        readFields();
        if (t.title.isEmpty()) {
            titleField.setError(getString(R.string.title_needed));
            titleField.requestFocus();
            return;
        }
        Model.Task saved = t.id > 0 ? repo.task(t.id) : null;
        if (saved != null) {
            t.spent = saved.spent;
            t.timerStart = saved.timerStart;
        }
        Repo.Change ch = repo.save(t, subs);
        for (Model.Attachment a : atts) {
            if (a.id != 0) continue;
            a.taskId = t.id;
            repo.addAttachment(a);
        }
        initial = json();
        if (ch.nextDue != null) Ui.toast(this, getString(R.string.done_next, Ui.day(this, ch.nextDue.toEpochDay())));
        long remind = t.remindOffset >= 0 ? repo.remindTime(t) : t.remindAt;
        if (remind > System.currentTimeMillis() && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFY);
            return;
        }
        if (remind > System.currentTimeMillis()) {
            AlarmManager am = getSystemService(AlarmManager.class);
            if (am != null && !am.canScheduleExactAlarms() && !prefs.raw().getBoolean("told_exact", false)) {
                prefs.raw().edit().putBoolean("told_exact", true).apply();
                Ui.toast(this, getString(R.string.exact_alarm_hint));
            }
        }
        finish();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_NOTIFY) {
            if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
                Ui.toast(this, getString(R.string.notify_denied));
            }
            finish();
        }
    }

    // ---------------------------------------------------------------- templates

    private void templates() {
        readFields();
        List<io.github.tanay7.tasks.data.Templates.Template> all = io.github.tanay7.tasks.data.Templates.list(prefs);
        List<String> items = new ArrayList<>();
        items.add(getString(R.string.save_as_template));
        for (io.github.tanay7.tasks.data.Templates.Template x : all) items.add(getString(R.string.use_template, x.name));
        show(new AlertDialog.Builder(this).setTitle(R.string.templates).setItems(items.toArray(new String[0]), (d, w) -> {
            if (w == 0) {
                Pickers.text(this, getString(R.string.template_name), t.title, 0, false, name -> {
                    if (name.trim().isEmpty()) return;
                    io.github.tanay7.tasks.data.Templates.save(prefs, io.github.tanay7.tasks.data.Templates.of(name.trim(), t, subs,
                            LocalDate.now().toEpochDay()));
                    Ui.toast(this, getString(R.string.template_saved, name.trim()));
                });
                return;
            }
            io.github.tanay7.tasks.data.Templates.Template x = all.get(w - 1);
            Runnable use = () -> {
                io.github.tanay7.tasks.data.Templates.apply(x, t, subs, LocalDate.now().toEpochDay(), repo);
                titleField.setText(t.title);
                notesField.setText(t.notes);
                fillAll();
            };
            if (isNew && t.title.isEmpty() && subs.isEmpty()) use.run();
            else Ui.confirm(this, getString(R.string.use_template_q, x.name), getString(R.string.use_template_msg),
                    getString(R.string.use_template_ok), use);
        }).setNegativeButton(android.R.string.cancel, null));
    }

    private void duplicate() {
        if (dirty()) repo.save(t, subs);
        long id = repo.duplicate(t.id);
        startActivity(new Intent(this, TaskActivity.class).putExtra(EXTRA_ID, id));
        finish();
    }

    private void share() {
        readFields();
        StringBuilder b = new StringBuilder(t.title);
        if (t.hasDue()) b.append("\n").append(getString(R.string.due_date)).append(": ").append(Ui.due(this, t));
        if (!t.notes.isEmpty()) b.append("\n\n").append(t.notes);
        for (Model.Subtask s : subs) b.append("\n").append(s.done ? "☑ " : "☐ ").append(s.title);
        Intent send = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, b.toString());
        startActivity(Intent.createChooser(send, getString(R.string.share)));
    }

    private void delete() {
        Runnable go = () -> {
            Repo.Change ch = repo.delete(Collections.singletonList(t.id));
            MainActivity.pending(getString(R.string.n_deleted, 1), ch);
            finish();
        };
        if (prefs.confirmDelete()) Ui.confirm(this, getString(R.string.delete_q, 1), getString(R.string.delete_msg), getString(R.string.delete), go);
        else go.run();
    }

    // ---------------------------------------------------------------- state as JSON (rotation, folding, resizing)

    private String json() {
        try {
            JSONObject o = new JSONObject();
            o.put("id", t.id).put("title", t.title).put("notes", t.notes).put("status", t.statusId).put("priority", t.priority)
                    .put("project", t.projectId).put("due", t.due).put("time", t.dueTime).put("start", t.start)
                    .put("remindAt", t.remindAt).put("remindOffset", t.remindOffset).put("repeat", t.repeat)
                    .put("estimate", t.estimate).put("spent", t.spent).put("timer", t.timerStart).put("created", t.created)
                    .put("updated", t.updated).put("completed", t.completed).put("pinned", t.pinned);
            JSONArray tags = new JSONArray();
            for (Long id : t.tagIds) tags.put(id);
            o.put("tags", tags);
            JSONArray deps = new JSONArray();
            for (Long id : t.dependsOn) deps.put(id);
            o.put("deps", deps);
            JSONArray sa = new JSONArray();
            for (Model.Subtask s : subs) sa.put(new JSONObject().put("id", s.id).put("title", s.title).put("done", s.done));
            o.put("subs", sa);
            JSONArray aa = attachmentsJson(atts);
            if (aa.length() > 0) o.put("atts", aa);
            return o.toString();
        } catch (JSONException e) {
            return "";
        }
    }

    /** The attachments that aren't saved with a task yet. */
    static JSONArray attachmentsJson(List<Model.Attachment> list) {
        JSONArray aa = new JSONArray();
        try {
            for (Model.Attachment a : list) {
                if (a.id != 0) continue;
                aa.put(new JSONObject().put("name", a.name).put("mime", a.mime).put("file", a.file).put("size", a.size)
                        .put("added", a.added));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
        return aa;
    }

    private void readAttachments(JSONArray aa) throws JSONException {
        for (int i = 0; i < aa.length(); i++) {
            JSONObject ao = aa.getJSONObject(i);
            Model.Attachment a = new Model.Attachment();
            a.name = ao.getString("name");
            a.mime = ao.getString("mime");
            a.file = ao.getString("file");
            a.size = ao.getLong("size");
            a.added = ao.getLong("added");
            if (Attachments.safeName(a.file)) atts.add(a);
        }
    }

    private void fromJson(String s) {
        t = new Model.Task();
        subs = new ArrayList<>();
        atts = new ArrayList<>();
        try {
            JSONObject o = new JSONObject(s);
            t.id = o.getLong("id");
            t.title = o.getString("title");
            t.notes = o.getString("notes");
            t.statusId = o.getLong("status");
            t.priority = o.getInt("priority");
            t.projectId = o.getLong("project");
            t.due = o.getLong("due");
            t.dueTime = o.getInt("time");
            t.start = o.getLong("start");
            t.remindAt = o.getLong("remindAt");
            t.remindOffset = o.getInt("remindOffset");
            t.repeat = o.getString("repeat");
            t.estimate = o.getInt("estimate");
            t.spent = o.getLong("spent");
            t.timerStart = o.getLong("timer");
            t.created = o.getLong("created");
            t.updated = o.getLong("updated");
            t.completed = o.getLong("completed");
            t.pinned = o.getBoolean("pinned");
            JSONArray tags = o.getJSONArray("tags");
            for (int i = 0; i < tags.length(); i++) t.tagIds.add(tags.getLong(i));
            JSONArray deps = o.optJSONArray("deps");
            if (deps != null) for (int i = 0; i < deps.length(); i++) t.dependsOn.add(deps.getLong(i));
            JSONArray sa = o.getJSONArray("subs");
            for (int i = 0; i < sa.length(); i++) {
                JSONObject so = sa.getJSONObject(i);
                Model.Subtask st = new Model.Subtask();
                st.id = so.getLong("id");
                st.title = so.getString("title");
                st.done = so.getBoolean("done");
                subs.add(st);
            }
            JSONArray aa = o.optJSONArray("atts");
            if (aa != null) readAttachments(aa);
        } catch (JSONException e) {
            if (t.statusId == 0) t.statusId = repo.todoStatus();
        }
    }
}
