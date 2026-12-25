package io.github.tanay7.tasks.system;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.widget.RemoteViews;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Notes;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.ui.AddItemActivity;

/** Home-screen widget with a checklist: tick things off and add new ones without opening the app. */
public class NotesWidget extends AppWidgetProvider {

    private static final int MAX_ITEMS = 60;

    /** Which checklist a widget shows (0 = the one on top). */
    private static SharedPreferences chosen(Context c) {
        return c.getSharedPreferences("note_widgets", Context.MODE_PRIVATE);
    }

    public static long list(Context c, int widget) {
        return chosen(c).getLong(String.valueOf(widget), 0);
    }

    public static void choose(Context c, int widget, long list) {
        chosen(c).edit().putLong(String.valueOf(widget), list).apply();
        update(c, AppWidgetManager.getInstance(c), new int[]{widget});
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c, m, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, new int[]{id});
    }

    @Override
    public void onDeleted(Context c, int[] ids) {
        SharedPreferences.Editor e = chosen(c).edit();
        for (int id : ids) e.remove(String.valueOf(id));
        e.apply();
    }

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(c, NotesWidget.class));
        if (ids != null && ids.length > 0) update(c, m, ids);
    }

    static void update(Context c, AppWidgetManager m, int[] ids) {
        Notes notes = Repo.get(c).notes();
        for (int id : ids) {
            Model.Note n = notes.get(list(c, id));
            if (n == null || n.kind != Notes.KIND_LIST) n = notes.quick();
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_notes);
            int total = n == null ? 0 : n.items.size(), ticked = n == null ? 0 : n.done();
            v.setTextViewText(R.id.w_title, n == null ? c.getString(R.string.quick_list)
                    : n.title.isEmpty() ? c.getString(R.string.checklist) : n.title);
            v.setTextViewText(R.id.w_count, total == 0 ? c.getString(R.string.widget_list_empty)
                    : c.getString(R.string.n_of_n, ticked, total));
            v.setProgressBar(R.id.w_progress, 100, total == 0 ? 0 : Math.round(100f * ticked / total), false);
            v.setOnClickPendingIntent(R.id.w_header, Reminders.openApp(c, Prefs.TAB_NOTES));
            Intent add = new Intent(c, AddItemActivity.class).putExtra(AddItemActivity.EXTRA_LIST, n == null ? 0 : n.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 6000 + id, add,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
            RemoteViews.RemoteCollectionItems.Builder items = new RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true).setViewTypeCount(1);
            int shown = 0;
            if (n != null) for (Model.NoteItem i : n.items) {
                if (i.done() || shown++ >= MAX_ITEMS) break;
                items.addItem(i.id, item(c, i));
            }
            v.setRemoteAdapter(R.id.w_list, items.build());
            v.setEmptyView(R.id.w_list, R.id.w_empty);
            v.setTextViewText(R.id.w_empty, c.getString(total == 0 ? R.string.widget_list_hint : R.string.widget_all_done));
            v.setPendingIntentTemplate(R.id.w_list, PendingIntent.getActivity(c, 3001, new Intent(c, WidgetAction.class),
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            m.updateAppWidget(id, v);
        }
    }

    private static RemoteViews item(Context c, Model.NoteItem i) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_item);
        r.setTextViewText(R.id.w_item_title, i.title);
        boolean remind = i.remindAt > System.currentTimeMillis();
        r.setTextViewText(R.id.w_item_meta, remind ? "🔔" : "");
        r.setInt(R.id.w_item_check, "setColorFilter", c.getColor(R.color.widget_text2));
        r.setContentDescription(R.id.w_item_check, c.getString(R.string.mark_done_x, i.title));
        r.setOnClickFillInIntent(R.id.w_item_check, new Intent().putExtra(WidgetAction.EXTRA_ITEM, i.id));
        r.setOnClickFillInIntent(R.id.w_item_text, new Intent().putExtra(WidgetAction.EXTRA_NOTES, true));
        return r;
    }
}
