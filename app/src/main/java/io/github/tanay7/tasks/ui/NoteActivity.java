package io.github.tanay7.tasks.ui;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;

/**
 * A plain note: a title, as much text as wanted, photos, drawings and files. It saves itself on
 * leaving. A checklist opens here for its photos and drawings (its lines are written on the Notes page).
 */
public class NoteActivity extends BaseActivity {

    public static final String EXTRA_ID = "note";
    static final String EXTRA_DRAW = "draw", EXTRA_FOLDER = "folder";

    private long id;
    /** This screen made the note: it goes again when nothing is written or added. */
    private boolean made;
    private boolean list;
    private String folder = "";
    private EditText title, body;
    private FlowLayout links, about;
    private AttachmentBox files;
    private final List<Model.Attachment> atts = new ArrayList<>();
    private String savedTitle = "", savedBody = "";
    private boolean gone;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = state != null ? state.getLong(EXTRA_ID) : getIntent().getLongExtra(EXTRA_ID, 0);
        made = state != null && state.getBoolean("made");
        if (getIntent().getStringExtra(EXTRA_FOLDER) != null) folder = getIntent().getStringExtra(EXTRA_FOLDER);
        Model.Note n = id == 0 ? null : repo.notes().get(id);
        if (id != 0 && n == null) {
            finish();
            return;
        }
        list = n != null && n.kind == Notes.KIND_LIST;
        LinearLayout c = screen(getString(list ? R.string.checklist : R.string.note));
        action(R.drawable.ic_share, R.string.share, this::share);
        action(R.drawable.ic_print, R.string.export_print, () -> {
            save();
            if (id > 0) startActivity(ExportActivity.open(this, ExportActivity.NOTE, id, false));
        });
        action(R.drawable.ic_delete, R.string.delete, this::delete);
        action(R.drawable.ic_check, R.string.save, this::finish);
        title = Kit.field(this);
        title.setTextSize(20);
        title.setTypeface(Kit.medium());
        title.setBackground(null);
        title.setHint(R.string.note_title);
        title.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        title.setSingleLine(true);
        c.addView(title);
        about = Kit.flow(this);
        about.setPadding(0, 0, 0, Ui.dp(this, 10));
        c.addView(about);
        c.addView(Kit.divider(this));
        body = Kit.field(this);
        body.setBackground(null);
        body.setHint(R.string.note_hint);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Notes.MAX_TEXT)});
        body.setLineSpacing(Ui.dp(this, 3), 1);
        if (list) {
            Model.Note bare = new Model.Note();
            bare.prices = n.prices;
            bare.items.addAll(n.items);
            TextView lines = Kit.text(this, Notes.text(bare), 16, R.color.text2);
            lines.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14));
            c.addView(lines, new LinearLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        } else {
            // the whole screen under the title is the note
            c.addView(body, new LinearLayout.LayoutParams(Kit.MATCH, Kit.WRAP, 1));
        }
        links = Kit.flow(this);
        c.addView(links);
        c.addView(Kit.label(this, getString(R.string.photos_and_drawings)));
        LinearLayout box = Kit.card(this);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        c.addView(box, Kit.lp(Kit.MATCH, Kit.WRAP));
        if (n != null) {
            savedTitle = n.title;
            savedBody = n.body;
            atts.addAll(n.files);
        }
        files = new AttachmentBox(this, box, atts, a -> {
            if (gone) return false;
            a.noteId = saved();
            repo.addAttachment(a);
            return true;
        });
        if (state != null) files.capture = state.getString("capture");
        files.fill();
        fillAbout();
        title.setText(savedTitle);
        body.setText(savedBody);
        body.addTextChangedListener(new NotesPage.Typed(this::showLinks));
        showLinks();
        if (state != null) {
            EditText on = state.getBoolean("in_title") || list ? title : body;
            on.requestFocus();
            on.setSelection(Math.min(on.length(), state.getInt("cursor")));
        } else if (getIntent().getBooleanExtra(EXTRA_DRAW, false)) {
            files.draw();
        } else if (id == 0) {
            body.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    /** Its reminder, colour and folder. */
    private void fillAbout() {
        Model.Note n = id == 0 ? null : repo.notes().get(id);
        boolean remind = n != null && n.remindAt > System.currentTimeMillis();
        String in = n != null ? n.folder : folder;
        about.removeAllViews();
        about.addView(Kit.chip(this, "🔔 " + (remind ? Ui.dateTime(this, n.remindAt) : getString(R.string.remind_me)), remind, v ->
                Pickers.moment(this, getString(R.string.remind_me), remind ? n.remindAt : 0, at -> {
                    repo.notes().remind(saved(), at);
                    fillAbout();
                    if (at > 0) needNotifications();
                })));
        View color = n != null && n.color != 0 ? Kit.colorChip(this, getString(R.string.color), n.color, true, v -> color(n.color))
                : Kit.chip(this, "🎨 " + getString(R.string.color), false, v -> color(0));
        about.addView(color);
        about.addView(Kit.chip(this, "📁 " + (in.isEmpty() ? getString(R.string.folder) : in), !in.isEmpty(), v ->
                Pickers.name(this, getString(R.string.folder), repo.notes().folders(), in, R.string.new_folder, R.string.no_folder,
                        R.drawable.ic_folder, s -> {
                            folder = s;
                            repo.notes().folder(saved(), s);
                            fillAbout();
                        })));
    }

    private void color(int current) {
        Pickers.color(this, getString(R.string.color), current, color -> {
            repo.notes().color(saved(), color);
            fillAbout();
        });
    }

    private String shownLinks = "";

    private void showLinks() {
        List<String> all = Links.in(body.getText().toString());
        if (all.toString().equals(shownLinks)) return;
        shownLinks = all.toString();
        links.removeAllViews();
        links.setVisibility(all.isEmpty() ? View.GONE : View.VISIBLE);
        for (String link : all) {
            links.addView(Kit.chip(this, getString(R.string.open_link, Links.host(link)), false, v -> Links.open(this, link)));
        }
    }

    private void save() {
        if (gone || title == null) return;
        String t = title.getText().toString().trim(), b = body.getText().toString();
        if (t.equals(savedTitle) && b.equals(savedBody)) return;
        if (id == 0) {
            if (t.isEmpty() && b.trim().isEmpty()) return;
            id = repo.notes().create(Notes.KIND_TEXT, t, b, folder);
            made = true;
        } else if (list) {
            repo.notes().rename(id, t);
        } else {
            repo.notes().save(id, t, b);
        }
        savedTitle = t;
        savedBody = b;
    }

    /** The note's id: something is added to it, so there has to be one. */
    private long saved() {
        save();
        if (id == 0) {
            id = repo.notes().create(Notes.KIND_TEXT, "", "", folder);
            made = true;
        }
        return id;
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (files != null) files.onResult(requestCode, resultCode, data);
    }

    @Override
    protected void onPause() {
        save();
        if (isFinishing() && made && !gone) {
            Model.Note n = repo.notes().get(id);
            if (n != null && n.title.isEmpty() && n.body.trim().isEmpty() && n.files.isEmpty() && !files.busy()) {
                repo.notes().purge(Collections.singletonList(n));
                gone = true;
            }
        }
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        save();
        out.putLong(EXTRA_ID, id);
        out.putBoolean("made", made);
        if (title == null) return;
        out.putString("capture", files.capture);
        out.putBoolean("in_title", title.hasFocus());
        out.putInt("cursor", Math.max(0, (title.hasFocus() ? title : body).getSelectionStart()));
    }

    private void share() {
        save();
        Model.Note n = id == 0 ? null : repo.notes().get(id);
        if (n != null) NotesPage.share(this, n);
    }

    private void delete() {
        save();
        gone = true;
        if (id != 0) {
            repo.notes().delete(id);
            Ui.toast(this, getString(R.string.moved_to_trash, savedTitle.isEmpty() ? getString(R.string.note) : savedTitle));
        }
        finish();
    }
}
