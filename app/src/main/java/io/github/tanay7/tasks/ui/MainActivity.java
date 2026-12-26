package io.github.tanay7.tasks.ui;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * The main screen: Today, Tasks, Notes, Board, Calendar and Stats. Phones get a bottom navigation bar;
 * wider windows (tablets, unfolded foldables, landscape, desktop windows) get a navigation rail.
 */
public class MainActivity extends BaseActivity implements TaskRow.Host, Repo.Listener {

    public static final String EXTRA_TAB = "tab";
    /** What to show on that page; from the guide also the topic to lead back to. */
    public static final String EXTRA_GO = "go";
    static final String EXTRA_GUIDE = "guide";
    public static final String ACTION_QUICK_ADD = "io.github.tanay7.tasks.QUICK_ADD";

    static final int[] TAB_NAMES = {R.string.tab_today, R.string.tab_tasks, R.string.tab_board, R.string.tab_calendar,
            R.string.tab_stats, R.string.tab_notes};
    static final int[] TAB_ICONS = {R.drawable.ic_today, R.drawable.ic_list, R.drawable.ic_board, R.drawable.ic_calendar,
            R.drawable.ic_pie, R.drawable.ic_note};
    /** The order they are shown in (their numbers are saved in the settings and the shortcuts). */
    static final int[] TAB_ORDER = {Prefs.TAB_TODAY, Prefs.TAB_TASKS, Prefs.TAB_NOTES, Prefs.TAB_BOARD, Prefs.TAB_CALENDAR,
            Prefs.TAB_STATS};

    private Page[] pages;
    private int tab;
    private boolean wide;

    private LinearLayout appbarRow;
    private TextView title;
    private LinearLayout barActions;
    private FrameLayout pageFrame;
    private ImageButton fab;
    private final android.util.SparseArray<View> navItems = new android.util.SparseArray<>();
    private View nav;

    final Set<Long> selected = new LinkedHashSet<>();
    /** A message (with Undo) left by another screen, shown when this one comes back. */
    private static CharSequence pendingText;
    private static Repo.Change pendingChange;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean refreshPosted;
    /** The last quick add, open or not. */
    QuickAdd quickAdd;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        pages = new Page[]{new TodayPage(this), new TasksPage(this), new BoardPage(this), new CalendarPage(this),
                new StatsPage(this), new NotesPage(this)};
        int start = prefs.startTab();
        if (start < 0 || start >= pages.length) start = Prefs.TAB_TODAY;
        tab = state != null ? state.getInt("tab", start) : getIntent().getIntExtra(EXTRA_TAB, start);
        if (state != null) {
            for (int i = 0; i < pages.length; i++) {
                pages[i].restore(state);
                pages[i].pendingScrollY = state.getInt("scroll_" + i, 0);
            }
            long[] sel = state.getLongArray("selected");
            if (sel != null) for (long id : sel) selected.add(id);
        }
        build();
        repo.addListener(this);
        if (state == null) handleIntent(getIntent());
        else if (state.getBundle("quick_add") != null) {
            handler.post(() -> QuickAdd.restore(this, repo, state.getBundle("quick_add")));
        }
    }

    @Override
    protected void onDestroy() {
        if (quickAdd != null && quickAdd.showing()) quickAdd.dialog.dismiss();
        repo.removeListener(this);
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("tab", tab);
        if (quickAdd != null) out.putBundle("quick_add", quickAdd.save());
        for (int i = 0; i < pages.length; i++) {
            pages[i].save(out);
            if (pages[i].scroll != null) out.putInt("scroll_" + i, pages[i].scroll.getScrollY());
        }
        long[] sel = new long[selected.size()];
        int k = 0;
        for (Long id : selected) sel[k++] = id;
        out.putLongArray("selected", sel);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        int t = intent.getIntExtra(EXTRA_TAB, -1);
        if (t >= 0 && t < pages.length) show(t);
        handleIntent(intent);
    }

    private void handleIntent(Intent intent) {
        if (intent != null && ACTION_QUICK_ADD.equals(intent.getAction())) {
            handler.post(() -> QuickAdd.show(this, repo, pages[tab].quickAddDefaults()));
        }
        String what = intent == null ? null : intent.getStringExtra(EXTRA_GO);
        if (what != null) handler.post(() -> go(what, intent.getStringExtra(EXTRA_GUIDE)));
    }

    /** Shows what a button or an example in the guide is about, with a way back to it. */
    private void go(String what, String topic) {
        CalendarPage calendar = (CalendarPage) pages[Prefs.TAB_CALENDAR];
        long today = java.time.LocalDate.now().toEpochDay();
        switch (what) {
            case "month": calendar.open(CalendarPage.MONTH, today); break;
            case "week": calendar.open(CalendarPage.WEEK, today); break;
            case "day": calendar.open(CalendarPage.DAY, today); break;
            case "timeline": calendar.open(CalendarPage.TIMELINE, today); break;
            case "board": case "matrix":
                prefs.boardMatrix(what.equals("matrix"));
                refreshNow();
                break;
            case "notes": case "thoughts": case "drawings":
                prefs.notesPart(what.equals("thoughts") ? NotesPage.THOUGHTS : what.equals("drawings") ? NotesPage.DRAWINGS : NotesPage.LISTS);
                refreshNow();
                break;
            default:
                if (what.startsWith("find:")) ((TasksPage) pages[Prefs.TAB_TASKS]).find(what.substring(5));
        }
        Guide.Topic t = topic == null ? null : Guide.topic(this, topic);
        if (t != null) snack(getString(R.string.guide_from, t.title), getString(R.string.guide_back), () -> startActivity(GuideActivity.open(this, topic)));
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!io.github.tanay7.tasks.system.Lock.needsUnlock(prefs)) Problems.offer(this);
        // coming back to the same data (a dialog, another app, the editor closed without a change): nothing to redraw
        if (!shownKey().equals(drawn)) refreshNow();
        else updateBar();
        for (Page p : pages) p.onResumed();
        if (pendingText != null) {
            final Repo.Change ch = pendingChange;
            snack(pendingText, ch == null ? null : getString(R.string.undo), ch == null ? null : () -> repo.undo(ch));
            pendingText = null;
            pendingChange = null;
        }
    }

    static void pending(CharSequence text, Repo.Change change) {
        pendingText = text;
        pendingChange = change;
    }

    @Override
    protected void onPause() {
        super.onPause();
        for (Page p : pages) p.onPaused();
    }

    @Override
    public void onDataChanged() {
        if (refreshPosted) return;
        refreshPosted = true;
        handler.post(this::refreshNow);
    }

    void refreshNow() {
        refreshPosted = false;
        if (!selected.isEmpty()) selected.retainAll(Repo.ids(repo.tasks()));
        pages[tab].refresh();
        drawn = shownKey();
        updateBar();
    }

    static final int REQ_CALENDAR = 71;

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode != REQ_CALENDAR) return;
        if (io.github.tanay7.tasks.system.PhoneCalendar.allowed(this)) refreshNow();
        else {
            prefs.phoneCalendar(false);
            snack(getString(R.string.phone_calendar_denied), null, null);
        }
    }

    private String drawn = "";

    /** What the page on screen was drawn from: the page, the data, the settings and the hour. */
    private String shownKey() {
        java.time.LocalDateTime now = java.time.LocalDateTime.now();
        return tab + "/" + System.identityHashCode(repo) + "/" + repo.version() + "/" + now.toLocalDate() + "/" + now.getHour()
                + "/" + prefs.raw().getAll().hashCode();
    }

    // ---------------------------------------------------------------- layout

    private void build() {
        wide = Ui.widthDp(this) >= 600;
        frame = new FrameLayout(this);
        frame.setBackgroundColor(getColor(R.color.bg));
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        frame.addView(body, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));

        LinearLayout main = Kit.column(this);
        // app bar
        appbarRow = Kit.row(this);
        appbarRow.setPadding(Ui.dp(this, 8), 0, Ui.dp(this, 4), 0);
        appbarRow.setMinimumHeight(Ui.dp(this, 60));
        appbarRow.setBackgroundColor(getColor(R.color.bg));
        title = Kit.single(Kit.bold(this, "", 24, R.color.text));
        title.setAccessibilityHeading(true);
        barActions = Kit.row(this);
        main.addView(appbarRow, Kit.lp(Kit.MATCH, Kit.WRAP));

        FrameLayout content = new FrameLayout(this);
        pageFrame = new FrameLayout(this);
        content.addView(pageFrame, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        fab = new ImageButton(this);
        fab.setImageResource(R.drawable.ic_add);
        fab.setImageTintList(ColorStateList.valueOf(getColor(R.color.on_primary)));
        fab.setBackgroundResource(R.drawable.bg_fab);
        fab.setElevation(Ui.dp(this, 6));
        fab.setOnClickListener(v -> pages[tab].add());
        fab.setOnLongClickListener(v -> {
            pages[tab].addInFull();
            return true;
        });
        FrameLayout.LayoutParams fl = new FrameLayout.LayoutParams(Ui.dp(this, 60), Ui.dp(this, 60));
        fl.gravity = Gravity.BOTTOM | Gravity.END;
        fl.setMargins(0, 0, Ui.dp(this, 18), Ui.dp(this, 18));
        content.addView(fab, fl);
        main.addView(content, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));

        nav = wide ? rail() : bottomNav();
        if (wide) {
            body.addView(nav, new LinearLayout.LayoutParams(Kit.WRAP, Kit.MATCH));
            body.addView(main, new LinearLayout.LayoutParams(0, Kit.MATCH, 1));
        } else {
            body.addView(main, new LinearLayout.LayoutParams(Kit.MATCH, 0, 1));
            body.addView(nav, new LinearLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
        }
        setContentView(frame);

        final int navBottom = nav.getPaddingBottom(), navTop = nav.getPaddingTop();
        final int barTop = appbarRow.getPaddingTop();
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            appbarRow.setPadding(appbarRow.getPaddingLeft(), barTop + bars.top, appbarRow.getPaddingRight(), appbarRow.getPaddingBottom());
            if (wide) {
                nav.setPadding(bars.left, navTop + bars.top, 0, bars.bottom);
                main.setPadding(0, 0, bars.right, 0);
                pageBottomInset = bars.bottom;
            } else {
                body.setPadding(bars.left, 0, bars.right, 0);
                nav.setPadding(0, navTop, 0, navBottom + bars.bottom);
                pageBottomInset = 0;
            }
            int imeExtra = Math.max(0, ime.bottom - (wide ? 0 : nav.getHeight()));
            ((FrameLayout.LayoutParams) fab.getLayoutParams()).bottomMargin = Ui.dp(this, 18) + pageBottomInset + imeExtra;
            Snack.bottomInset = (wide ? bars.bottom : nav.getHeight() > 0 ? nav.getHeight() : Ui.dp(this, 80));
            fab.requestLayout();
            // the page ends above the keyboard, so that the field being typed in can be scrolled into view
            pageFrame.setPadding(0, 0, 0, imeExtra);
            typing = imeExtra > 0;
            showFab();
            for (Page p : pages) p.onInsets(pageBottomInset);
            return insets;
        });
        frame.requestApplyInsets();
        show(tab);
    }

    int pageBottomInset;
    /** The keyboard is open. */
    private boolean typing;

    private void showFab() {
        boolean hidden = !selected.isEmpty() || !pages[tab].showFab() || typing && tab == Prefs.TAB_NOTES;
        fab.setVisibility(hidden ? View.GONE : View.VISIBLE);
        fab.setContentDescription(getString(pages[tab].addLabel()));
    }

    private View bottomNav() {
        LinearLayout bar = Kit.row(this);
        bar.setBackgroundColor(getColor(R.color.nav_bar));
        bar.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        bar.setElevation(Ui.dp(this, 3));
        for (int i : TAB_ORDER) {
            View item = navItem(i, false);
            bar.addView(item, new LinearLayout.LayoutParams(0, Kit.WRAP, 1));
        }
        return bar;
    }

    private View rail() {
        LinearLayout r = Kit.column(this);
        r.setGravity(Gravity.CENTER_HORIZONTAL);
        r.setPadding(0, Ui.dp(this, 12), 0, 0);
        r.setMinimumWidth(Ui.dp(this, 88));
        ImageButton settings = Kit.iconButton(this, R.drawable.ic_settings, R.string.settings,
                v -> startActivity(new Intent(this, SettingsActivity.class)));
        // closer together in a low window (a phone on its side), and it scrolls when even that is too much
        int gap = Math.max(0, Math.min(10, (getResources().getConfiguration().screenHeightDp - 88 - 56 * TAB_ORDER.length) / TAB_ORDER.length));
        for (int i : TAB_ORDER) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(this, 80), Kit.WRAP);
            lp.bottomMargin = Ui.dp(this, gap);
            r.addView(navItem(i, true), lp);
        }
        View fill = new View(this);
        r.addView(fill, new LinearLayout.LayoutParams(1, 0, 1));
        LinearLayout.LayoutParams sl = new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48));
        sl.bottomMargin = Ui.dp(this, gap + 6);
        r.addView(settings, sl);
        android.widget.ScrollView s = new android.widget.ScrollView(this);
        s.setBackgroundColor(getColor(R.color.nav_bar));
        s.setVerticalScrollBarEnabled(false);
        s.setFillViewport(true);
        s.addView(r, new FrameLayout.LayoutParams(Kit.WRAP, Kit.WRAP));
        return s;
    }

    private View navItem(int i, boolean rail) {
        LinearLayout item = Kit.column(this);
        item.setGravity(Gravity.CENTER_HORIZONTAL);
        item.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        FrameLayout pillBox = new FrameLayout(this);
        View pill = new View(this);
        pill.setBackgroundResource(R.drawable.bg_nav_indicator);
        // six side by side on a narrow phone
        int pillDp = rail ? 60 : Math.max(36, Math.min(60, Ui.widthDp(this) / TAB_ORDER.length - 6));
        pillBox.addView(pill, new FrameLayout.LayoutParams(Ui.dp(this, pillDp), Ui.dp(this, 32), Gravity.CENTER));
        ImageView icon = Kit.vector(this, TAB_ICONS[i], getColor(R.color.text2), 24);
        pillBox.addView(icon, new FrameLayout.LayoutParams(Ui.dp(this, 24), Ui.dp(this, 24), Gravity.CENTER));
        item.addView(pillBox, Kit.lp(Ui.dp(this, pillDp), Ui.dp(this, 32)));
        TextView label = Kit.single(Kit.bold(this, getString(TAB_NAMES[i]), 12, R.color.text2));
        label.setGravity(Gravity.CENTER);
        label.setPadding(0, Ui.dp(this, 4), 0, 0);
        Kit.fit(label, 9);
        item.addView(label, Kit.lp(Kit.MATCH, Kit.WRAP));
        item.setMinimumHeight(Ui.dp(this, rail ? 56 : 56));
        item.setBackgroundResource(R.drawable.bg_drawer_item);
        item.setContentDescription(getString(TAB_NAMES[i]));
        item.setOnClickListener(v -> {
            if (tab == i) pages[i].scrollToTop();
            else show(i);
        });
        navItems.put(i, item);
        return item;
    }

    void show(int i) {
        if (i != tab) clearSelection();
        tab = i;
        prefs.lastTab(i);
        pageFrame.removeAllViews();
        View v = pages[i].view();
        if (v.getParent() instanceof android.view.ViewGroup) ((android.view.ViewGroup) v.getParent()).removeView(v);
        pageFrame.addView(v, new FrameLayout.LayoutParams(Kit.MATCH, Kit.MATCH));
        for (int k : TAB_ORDER) {
            View item = navItems.get(k);
            boolean on = k == i;
            FrameLayout box = (FrameLayout) ((LinearLayout) item).getChildAt(0);
            box.getChildAt(0).setSelected(on);
            ((ImageView) box.getChildAt(1)).setImageTintList(ColorStateList.valueOf(getColor(on ? R.color.on_primary_container : R.color.text2)));
            TextView label = (TextView) ((LinearLayout) item).getChildAt(1);
            label.setTextColor(getColor(on ? R.color.text : R.color.text2));
            item.setSelected(on);
            item.setStateDescription(on ? getString(R.string.selected) : null);
        }
        pages[i].refresh();
        drawn = shownKey();
        updateBar();
    }

    // ---------------------------------------------------------------- app bar and selection

    void updateBar() {
        appbarRow.removeAllViews();
        barActions.removeAllViews();
        // in selection mode the actions sit in a scroller of their own: take them out of it
        if (barActions.getParent() instanceof android.view.ViewGroup) {
            ((android.view.ViewGroup) barActions.getParent()).removeView(barActions);
        }
        if (!selected.isEmpty()) {
            ImageButton close = Kit.iconButton(this, R.drawable.ic_close, R.string.clear_selection, v -> clearSelection());
            close.setImageTintList(ColorStateList.valueOf(getColor(R.color.text)));
            appbarRow.addView(close);
            title.setText(getString(R.string.n_selected, selected.size()));
            title.setTextSize(20);
            LinearLayout.LayoutParams tl = new LinearLayout.LayoutParams(Kit.WRAP, Kit.WRAP);
            tl.setMarginStart(Ui.dp(this, 4));
            tl.setMarginEnd(Ui.dp(this, 8));
            appbarRow.addView(title, tl);
            Batch.actions(this, barActions);
            // the count stays readable; the actions scroll in the space left on narrow screens
            android.widget.HorizontalScrollView hs = new android.widget.HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setFillViewport(true);
            barActions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
            hs.addView(barActions, new FrameLayout.LayoutParams(Kit.MATCH, Kit.WRAP));
            appbarRow.addView(hs, Kit.weight(1));
            appbarRow.setBackgroundColor(getColor(R.color.surface2));
            showFab();
            interceptBack(true, this::clearSelection);
            return;
        }
        appbarRow.setBackgroundColor(getColor(R.color.bg));
        title.setText(pages[tab].title());
        title.setTextSize(24);
        LinearLayout.LayoutParams tl = Kit.weight(1);
        tl.setMarginStart(Ui.dp(this, 10));
        appbarRow.addView(title, tl);
        pages[tab].appbarActions(barActions);
        if (io.github.tanay7.tasks.system.Focus.state(this).active()) {
            addBarAction(R.drawable.ic_timer, R.string.focus_timer, () -> startActivity(new Intent(this, FocusActivity.class)));
        }
        if (!wide) addBarAction(R.drawable.ic_settings, R.string.settings, () -> startActivity(new Intent(this, SettingsActivity.class)));
        appbarRow.addView(barActions);
        showFab();
        interceptBack(pages[tab].handlesBack(), () -> pages[tab].onBack());
    }

    ImageButton addBarAction(int icon, int description, Runnable r) {
        ImageButton b = Kit.iconButton(this, icon, description, v -> r.run());
        b.setImageTintList(ColorStateList.valueOf(getColor(R.color.text)));
        barActions.addView(b);
        return b;
    }

    void clearSelection() {
        if (selected.isEmpty()) return;
        selected.clear();
        pages[tab].refresh();
        updateBar();
    }

    Page currentPage() {
        return pages[tab];
    }

    // ---------------------------------------------------------------- TaskRow.Host

    @Override
    public void open(Model.Task t) {
        startActivity(new Intent(this, TaskActivity.class).putExtra(TaskActivity.EXTRA_ID, t.id));
    }

    @Override
    public void toggleDone(Model.Task t, View from) {
        boolean wasClosed = Model.isClosed(repo.kind(t.statusId));
        Repo.Change ch = repo.toggleDone(t.id);
        if (!wasClosed) Ui.tick(from);
        String msg = wasClosed ? getString(R.string.reopened, t.title) : ch.nextDue != null
                ? getString(R.string.done_next, Ui.day(this, ch.nextDue.toEpochDay())) : getString(R.string.done_task, t.title);
        snack(msg, getString(R.string.undo), () -> repo.undo(ch));
    }

    @Override
    public boolean swipes() {
        return prefs.swipe();
    }

    @Override
    public void reschedule(Model.Task t) {
        Pickers.date(this, t.due, t.hasDue(), day -> {
            if (day == t.due) return;
            Repo.Change ch = repo.setDue(java.util.Collections.singletonList(t.id), day);
            snack(day == Model.NO_DATE ? getString(R.string.date_removed, t.title)
                    : getString(R.string.moved_to, t.title, Ui.day(this, day)), getString(R.string.undo), () -> repo.undo(ch));
        });
    }

    @Override
    public void toggleSelected(Model.Task t) {
        if (!selected.remove(t.id)) selected.add(t.id);
        pages[tab].refresh();
        updateBar();
    }

    @Override
    public boolean selecting() {
        return !selected.isEmpty();
    }

    @Override
    public boolean isSelected(long id) {
        return selected.contains(id);
    }

    /** Shows the Tasks page with the filter just saved in the settings (from the Stats page). */
    void recreatePagesQuery() {
        ((TasksPage) pages[Prefs.TAB_TASKS]).reloadQuery();
        show(Prefs.TAB_TASKS);
    }

    void openNew(QuickAdd.Defaults d) {
        Intent i = new Intent(this, TaskActivity.class);
        if (d != null) d.put(i);
        startActivity(i);
    }
}
