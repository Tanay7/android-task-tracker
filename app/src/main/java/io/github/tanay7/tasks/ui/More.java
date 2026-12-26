package io.github.tanay7.tasks.ui;

import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.List;

import io.github.tanay7.tasks.R;

/** The screens beside the tabs, one tap away from Today. */
final class More {

    private More() {}

    static void show(MainActivity a) {
        List<Pickers.Option> opts = new ArrayList<>();
        List<Runnable> runs = new ArrayList<>();
        int blue = a.getColor(R.color.primary);
        opts.add(new Pickers.Option(a.getString(R.string.thoughts), a.getString(R.string.thoughts_sub), blue, R.drawable.ic_thought));
        runs.add(() -> Thoughts.show(a));
        opts.add(new Pickers.Option(a.getString(R.string.drawings), a.getString(R.string.drawings_sub), blue, R.drawable.ic_draw));
        runs.add(() -> Drawings.show(a));
        opts.add(new Pickers.Option(a.getString(R.string.habits), a.getString(R.string.habits_sub), blue, R.drawable.ic_flame));
        runs.add(() -> habits(a));
        opts.add(new Pickers.Option(a.getString(R.string.goals), a.getString(R.string.goals_sub), blue, R.drawable.ic_target));
        runs.add(() -> goals(a));
        opts.add(new Pickers.Option(a.getString(R.string.weekly_review), a.getString(R.string.weekly_review_sub), blue, R.drawable.ic_trend));
        runs.add(() -> review(a));
        opts.add(new Pickers.Option(a.getString(R.string.export_print), a.getString(R.string.export_print_sub), blue, R.drawable.ic_print));
        runs.add(() -> a.startActivity(ExportActivity.open(a, ExportActivity.TASKS, 0, false)));
        opts.add(new Pickers.Option(a.getString(R.string.focus_timer), a.getString(R.string.focus_timer_sub), blue, R.drawable.ic_timer));
        runs.add(() -> a.startActivity(FocusActivity.open(a, 0)));
        opts.add(new Pickers.Option(a.getString(R.string.how_to_use), a.getString(R.string.how_to_use_sub), blue, R.drawable.ic_help));
        runs.add(() -> a.startActivity(GuideActivity.open(a, null)));
        Pickers.choose(a, a.getString(R.string.more_tools), opts, -1, i -> runs.get(i).run());
    }

    static void habits(Context c) {
        c.startActivity(new Intent(c, HabitsActivity.class));
    }

    static void review(Context c) {
        c.startActivity(new Intent(c, ReviewActivity.class));
    }

    static void search(Context c) {
        c.startActivity(new Intent(c, SearchActivity.class));
    }

    static void goals(Context c) {
        c.startActivity(new Intent(c, GoalsActivity.class));
    }
}
