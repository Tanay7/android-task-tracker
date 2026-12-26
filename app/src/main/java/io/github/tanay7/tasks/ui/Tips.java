package io.github.tanay7.tasks.ui;

import android.app.StatusBarManager;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.graphics.drawable.Icon;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.time.LocalDate;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.system.AddTile;
import io.github.tanay7.tasks.system.TaskWidget;
import io.github.tanay7.tasks.system.ThoughtTile;

/** Small hints on the Today page for what isn't seen at first, one a day until all were read. */
final class Tips {

    static final int[] TEXTS = {R.string.tip_swipe, R.string.tip_quick_add, R.string.tip_share, R.string.tip_tile,
            R.string.tip_select, R.string.tip_views, R.string.tip_focus, R.string.tip_widget, R.string.tip_backup,
            R.string.tip_habits, R.string.tip_plan, R.string.tip_rules, R.string.tip_search, R.string.tip_thoughts,
            R.string.tip_draw};
    /** What the guide says about each. */
    static final String[] TOPICS = {"rows", "quick", "fromapps", "widgets", "rows", "views", "focus", "widgets", "backup",
            "habits", "day", "rules", "everything", "thoughts", "drawing"};

    private Tips() {}

    /** Today's tip, or null: the last one was read today, or there are none left. */
    static View card(MainActivity a, Runnable changed) {
        Prefs prefs = a.prefs;
        int n = prefs.tip();
        long today = LocalDate.now().toEpochDay();
        if (n >= TEXTS.length || prefs.tipDay() == today) return null;
        LinearLayout card = Kit.card(a);
        LinearLayout head = Kit.row(a);
        head.addView(Kit.vector(a, R.drawable.ic_magic, a.getColor(R.color.primary), 22));
        head.addView(Kit.hspace(a, 10));
        TextView title = Kit.bold(a, a.getString(R.string.tip), 15, R.color.text);
        head.addView(title, Kit.weight(1));
        card.addView(head);
        TextView text = Kit.text(a, a.getString(TEXTS[n]), 14, R.color.text2);
        text.setPadding(0, Ui.dp(a, 8), 0, Ui.dp(a, 10));
        card.addView(text);
        FlowLayout buttons = Kit.flow(a);
        Runnable read = () -> {
            prefs.tip(n + 1, today);
            changed.run();
        };
        if (TEXTS[n] == R.string.tip_tile) {
            buttons.addView(Kit.chip(a, a.getString(R.string.add_tile), true, v -> {
                addTile(a, false);
                read.run();
            }));
        } else if (TEXTS[n] == R.string.tip_widget && canPinWidget(a)) {
            buttons.addView(Kit.chip(a, a.getString(R.string.add_widget), true, v -> {
                addWidget(a);
                read.run();
            }));
        }
        buttons.addView(Kit.chip(a, a.getString(R.string.guide_show_me), false, v -> {
            a.startActivity(GuideActivity.open(a, TOPICS[n]));
            read.run();
        }));
        buttons.addView(Kit.chip(a, a.getString(R.string.got_it), false, v -> read.run()));
        buttons.addView(Kit.chip(a, a.getString(R.string.no_more_tips), false, v -> {
            // also none of those that a later version brings
            prefs.tip(1000, today);
            changed.run();
        }));
        card.addView(buttons);
        return card;
    }

    /** Android asks whether to add the "Add task" tile (or the one for a thought) to Quick Settings. */
    static void addTile(BaseActivity a, boolean thought) {
        StatusBarManager m = a.getSystemService(StatusBarManager.class);
        if (m == null) return;
        Context app = a.getApplicationContext();
        m.requestAddTileService(new ComponentName(a, thought ? ThoughtTile.class : AddTile.class),
                a.getString(thought ? R.string.new_thought : R.string.add_task),
                Icon.createWithResource(a, thought ? R.drawable.ic_thought : R.drawable.ic_add), a.getMainExecutor(), result -> {
                    if (result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED) {
                        Ui.toast(app, app.getString(R.string.tile_already));
                    }
                });
    }

    static boolean canPinWidget(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        return m != null && m.isRequestPinAppWidgetSupported();
    }

    static void addWidget(Context c) {
        if (canPinWidget(c)) AppWidgetManager.getInstance(c).requestPinAppWidget(new ComponentName(c, TaskWidget.class), null, null);
        else Ui.toast(c, c.getString(R.string.widget_by_hand));
    }
}
