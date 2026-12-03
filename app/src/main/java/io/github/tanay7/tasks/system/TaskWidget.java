package io.github.tanay7.tasks.system;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.widget.RemoteViews;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;
import io.github.tanay7.tasks.data.TaskQuery;
import io.github.tanay7.tasks.ui.MainActivity;

/** Home-screen widget: today's progress and the tasks due today or overdue; tick them off or open them. */
public class TaskWidget extends AppWidgetProvider {

    static final String ACTION_MIDNIGHT = "io.github.tanay7.tasks.WIDGET_MIDNIGHT";
    private static final int MAX_ITEMS = 40;

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] ids) {
        update(c, m, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context c, AppWidgetManager m, int id, Bundle options) {
        update(c, m, new int[]{id});
    }

    @Override
    public void onReceive(Context c, Intent intent) {
        if (ACTION_MIDNIGHT.equals(intent.getAction())) {
            updateAll(c);
            return;
        }
        super.onReceive(c, intent);
    }

    @Override
    public void onDisabled(Context c) {
        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) am.cancel(midnight(c));
    }

    public static void updateAll(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        if (m == null) return;
        int[] ids = m.getAppWidgetIds(new ComponentName(c, TaskWidget.class));
        if (ids == null || ids.length == 0) return;
        update(c, m, ids);
    }

    private static PendingIntent midnight(Context c) {
        Intent i = new Intent(c, TaskWidget.class).setAction(ACTION_MIDNIGHT);
        return PendingIntent.getBroadcast(c, 7, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void update(Context c, AppWidgetManager m, int[] ids) {
        Repo repo = Repo.get(c);
        Map<Long, Integer> kinds = repo.kinds();
        long today = LocalDate.now().toEpochDay();
        List<Model.Task> list = new ArrayList<>();
        int doneToday = 0, dueToday = 0;
        for (Model.Task t : repo.tasks()) {
            Integer k = kinds.get(t.statusId);
            boolean closed = k != null && Model.isClosed(k);
            boolean finishedToday = k != null && k == Model.KIND_DONE && t.completed > 0
                    && java.time.Instant.ofEpochMilli(t.completed).atZone(ZoneId.systemDefault()).toLocalDate().toEpochDay() == today;
            if (finishedToday) doneToday++;
            if (t.hasDue() && t.due == today) dueToday++;
            if (!closed && t.hasDue() && t.due <= today) list.add(t);
            else if (!closed && t.pinned) list.add(t);
        }
        Collections.sort(list, TaskQuery.comparator(TaskQuery.SORT_SMART, null, kinds));
        int total = list.size() + doneToday;
        int percent = total == 0 ? 0 : Math.round(100f * doneToday / total);

        for (int id : ids) {
            RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_today);
            v.setTextViewText(R.id.w_title, c.getString(R.string.tab_today));
            v.setTextViewText(R.id.w_count, total == 0 ? c.getString(R.string.widget_clear)
                    : c.getString(R.string.widget_progress, doneToday, total));
            v.setProgressBar(R.id.w_progress, 100, percent, false);
            v.setOnClickPendingIntent(R.id.w_header, Reminders.openApp(c, Prefs.TAB_TODAY));
            Intent add = new Intent(c, MainActivity.class).setAction(MainActivity.ACTION_QUICK_ADD)
                    .putExtra(MainActivity.EXTRA_TAB, Prefs.TAB_TODAY)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            v.setOnClickPendingIntent(R.id.w_add, PendingIntent.getActivity(c, 2000, add,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));

            RemoteViews.RemoteCollectionItems.Builder items = new RemoteViews.RemoteCollectionItems.Builder()
                    .setHasStableIds(true).setViewTypeCount(1);
            int n = 0;
            for (Model.Task t : list) {
                if (n++ >= MAX_ITEMS) break;
                items.addItem(t.id, item(c, t, today));
            }
            v.setRemoteAdapter(R.id.w_list, items.build());
            v.setEmptyView(R.id.w_list, R.id.w_empty);
            v.setTextViewText(R.id.w_empty, c.getString(dueToday == 0 && doneToday == 0 ? R.string.widget_nothing
                    : R.string.widget_all_done));
            Intent template = new Intent(c, WidgetAction.class);
            v.setPendingIntentTemplate(R.id.w_list, PendingIntent.getActivity(c, 3000, template,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE));
            m.updateAppWidget(id, v);
        }

        AlarmManager am = c.getSystemService(AlarmManager.class);
        if (am != null) {
            long next = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() + 30_000L;
            am.setWindow(AlarmManager.RTC, next, 15 * 60_000L, midnight(c));
        }
    }

    private static RemoteViews item(Context c, Model.Task t, long today) {
        RemoteViews r = new RemoteViews(c.getPackageName(), R.layout.widget_item);
        r.setTextViewText(R.id.w_item_title, t.title);
        String meta;
        if (t.hasDue() && t.due < today) {
            meta = c.getString(R.string.overdue);
            r.setTextColor(R.id.w_item_meta, c.getColor(R.color.widget_danger));
        } else {
            meta = t.dueTime >= 0 ? java.time.LocalTime.of(t.dueTime / 60, t.dueTime % 60)
                    .format(java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)) : "";
            r.setTextColor(R.id.w_item_meta, c.getColor(R.color.widget_text2));
        }
        r.setTextViewText(R.id.w_item_meta, meta);
        int tint = t.priority >= Model.P_HIGH ? c.getColor(R.color.widget_danger) : t.priority == Model.P_MEDIUM
                ? c.getColor(R.color.widget_warning) : c.getColor(R.color.widget_text2);
        r.setInt(R.id.w_item_check, "setColorFilter", tint);
        r.setContentDescription(R.id.w_item_check, c.getString(R.string.mark_done_x, t.title));
        r.setOnClickFillInIntent(R.id.w_item_check, new Intent().putExtra(WidgetAction.EXTRA_ID, t.id)
                .putExtra(WidgetAction.EXTRA_DONE, true));
        r.setOnClickFillInIntent(R.id.w_item_text, new Intent().putExtra(WidgetAction.EXTRA_ID, t.id));
        return r;
    }
}
