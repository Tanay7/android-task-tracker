package io.github.tanay7.tasks.ui;

import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;

/** A plain note: a title and as much text as wanted. It saves itself on leaving. */
public class NoteActivity extends BaseActivity {

    static final String EXTRA_ID = "note";

    private long id;
    private EditText title, body;
    private FlowLayout links;
    private String savedTitle = "", savedBody = "";
    private boolean gone;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        id = state != null ? state.getLong(EXTRA_ID) : getIntent().getLongExtra(EXTRA_ID, 0);
        Model.Note n = id == 0 ? null : repo.notes().get(id);
        if (id != 0 && n == null) {
            finish();
            return;
        }
        LinearLayout c = screen(getString(R.string.note));
        action(R.drawable.ic_share, R.string.share, this::share);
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
        c.addView(Kit.divider(this));
        body = Kit.field(this);
        body.setBackground(null);
        body.setHint(R.string.note_hint);
        body.setGravity(Gravity.TOP | Gravity.START);
        body.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        body.setFilters(new InputFilter[]{new InputFilter.LengthFilter(Notes.MAX_TEXT)});
        body.setLineSpacing(Ui.dp(this, 3), 1);
        // the whole screen under the title is the note
        c.addView(body, new LinearLayout.LayoutParams(Kit.MATCH, Kit.WRAP, 1));
        links = Kit.flow(this);
        c.addView(links);
        if (n != null) {
            savedTitle = n.title;
            savedBody = n.body;
        }
        title.setText(savedTitle);
        body.setText(savedBody);
        body.addTextChangedListener(new NotesPage.Typed(this::showLinks));
        showLinks();
        if (state != null) {
            EditText on = state.getBoolean("in_title") ? title : body;
            on.requestFocus();
            on.setSelection(Math.min(on.length(), state.getInt("cursor")));
        } else if (id == 0) {
            body.requestFocus();
            getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
    }

    private String shownLinks = "";

    private void showLinks() {
        java.util.List<String> all = Links.in(body.getText().toString());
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
            id = repo.notes().create(Notes.KIND_TEXT, t, b);
        } else {
            repo.notes().save(id, t, b);
        }
        savedTitle = t;
        savedBody = b;
    }

    @Override
    protected void onPause() {
        save();
        super.onPause();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        save();
        out.putLong(EXTRA_ID, id);
        if (title == null) return;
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
        if (id == 0) {
            finish();
            return;
        }
        String name = savedTitle.isEmpty() ? getString(R.string.note) : savedTitle;
        Ui.confirm(this, getString(R.string.delete_note_q, name), getString(R.string.delete_note_msg), getString(R.string.delete), () -> {
            gone = true;
            repo.notes().delete(id);
            finish();
        });
    }
}
