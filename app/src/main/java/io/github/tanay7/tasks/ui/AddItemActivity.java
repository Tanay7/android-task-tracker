package io.github.tanay7.tasks.ui;

import android.app.AlertDialog;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.system.Lock;
import io.github.tanay7.tasks.system.NotesWidget;

/**
 * Over the home screen or another app: writes down a thought, or something on the notes widget's
 * checklist, or chooses which checklist it shows.
 */
public class AddItemActivity extends BaseActivity {

    public static final String EXTRA_LIST = "list", EXTRA_THOUGHT = "thought";
    private AlertDialog dialog;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setBackgroundDrawable(new ColorDrawable(0));
        if (choosing()) setResult(RESULT_CANCELED);
    }

    private boolean choosing() {
        return AppWidgetManager.ACTION_APPWIDGET_CONFIGURE.equals(getIntent().getAction());
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dialog != null || isFinishing() || Lock.needsUnlock(prefs)) return;
        if (choosing()) choose();
        else if (getIntent().getBooleanExtra(EXTRA_THOUGHT, false)) {
            dialog = Thoughts.write(this, repo, () -> Ui.toast(getApplicationContext(), getString(R.string.thought_saved)));
        } else add(getIntent().getLongExtra(EXTRA_LIST, 0));
        dialog.setOnDismissListener(d -> finish());
    }

    private void add(long list) {
        Model.Note n = repo.notes().get(list);
        String name = n == null || n.title.isEmpty() ? getString(R.string.quick_list) : n.title;
        dialog = Pickers.text(this, name, "", R.string.first_item_hint, true, s -> {
            List<Model.NoteItem> items = Notes.parse(s);
            if (n != null && n.prices) for (Model.NoteItem i : items) Notes.readPrice(i);
            if (!items.isEmpty()) repo.notes().add(n == null ? 0 : n.id, items);
        });
    }

    private void choose() {
        int widget = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        List<Pickers.Option> options = new ArrayList<>();
        List<Long> ids = new ArrayList<>();
        options.add(new Pickers.Option(getString(R.string.list_on_top), getString(R.string.list_on_top_sub), 0, R.drawable.ic_pin));
        ids.add(0L);
        for (Model.Note n : repo.notes().all()) {
            if (n.kind != Notes.KIND_LIST) continue;
            options.add(new Pickers.Option(n.title.isEmpty() ? getString(R.string.checklist) : n.title, null, n.color, R.drawable.ic_checklist));
            ids.add(n.id);
        }
        dialog = Pickers.choose(this, getString(R.string.widget_which_list), options, ids.indexOf(NotesWidget.list(this, widget)), i -> {
            if (widget != AppWidgetManager.INVALID_APPWIDGET_ID) NotesWidget.choose(this, widget, ids.get(i));
            setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widget));
        });
    }
}
