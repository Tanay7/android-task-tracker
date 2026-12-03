package io.github.tanay7.tasks.data;

import android.content.Context;
import android.content.SharedPreferences;

/** Settings, kept in one SharedPreferences file. */
public final class Prefs {

    public static final String FILE = "settings";

    public static final int THEME_SYSTEM = 0, THEME_LIGHT = 1, THEME_DARK = 2, THEME_BLACK = 3, THEME_MIDNIGHT = 4,
            THEME_SEPIA = 5, THEME_OFF_WHITE = 6, THEME_WALNUT = 11, THEME_HIGH_CONTRAST = 58;
    public static final int THEME_COUNT = 59;
    public static final int SIZE_DEFAULT = 1;

    /** Pages of the main screen. */
    public static final int TAB_TODAY = 0, TAB_TASKS = 1, TAB_BOARD = 2, TAB_CALENDAR = 3, TAB_STATS = 4;

    private final SharedPreferences sp;

    public Prefs(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() {
        return sp;
    }

    private int i(String k, int d) { return sp.getInt(k, d); }
    private boolean b(String k, boolean d) { return sp.getBoolean(k, d); }
    private void put(String k, int v) { sp.edit().putInt(k, v).apply(); }
    private void put(String k, boolean v) { sp.edit().putBoolean(k, v).apply(); }
    private void put(String k, String v) { sp.edit().putString(k, v).apply(); }

    // ---- appearance (same choices as Budget Tracker)
    public int theme() { return i("theme", THEME_SYSTEM); }
    public void theme(int v) { put("theme", v); }
    public int accent() { return i("accent", 0); }
    public void accent(int v) { put("accent", v); }
    public String font() { return sp.getString("font", "system"); }
    public void font(String v) { put("font", v); }
    public int textSize() { return i("text_size", SIZE_DEFAULT); }
    public void textSize(int v) { put("text_size", v); }
    /** Rows with one line (compact) or with the notes' first line. */
    public boolean compact() { return b("compact", false); }
    public void compact(boolean v) { put("compact", v); }

    // ---- behaviour
    public int startTab() { return i("start_tab", TAB_TODAY); }
    public void startTab(int v) { put("start_tab", v); }
    public int lastTab() { return i("last_tab", -1); }
    public void lastTab(int v) { put("last_tab", v); }
    public boolean weekStartsSunday() { return b("week_sunday", false); }
    public void weekStartsSunday(boolean v) { put("week_sunday", v); }
    /** Minute of the day for reminders of tasks without a time. */
    public int reminderTime() { return i("remind_time", 9 * 60); }
    public void reminderTime(int v) { put("remind_time", v); }
    public boolean confirmDelete() { return b("confirm_delete", false); }
    public void confirmDelete(boolean v) { put("confirm_delete", v); }
    public boolean haptics() { return b("haptics", true); }
    public void haptics(boolean v) { put("haptics", v); }
    public boolean showCancelledOnBoard() { return b("board_cancelled", false); }
    public void showCancelledOnBoard(boolean v) { put("board_cancelled", v); }
    public int defaultPriority() { return i("default_priority", Model.P_NONE); }
    public void defaultPriority(int v) { put("default_priority", v); }
    /** Days to keep tasks in the trash. */
    public int trashDays() { return i("trash_days", 30); }
    public void trashDays(int v) { put("trash_days", v); }

    // ---- notifications
    public boolean digest() { return b("digest", false); }
    public void digest(boolean v) { put("digest", v); }
    public int digestTime() { return i("digest_time", 8 * 60); }
    public void digestTime(int v) { put("digest_time", v); }
    public boolean askedNotifications() { return b("asked_notif", false); }
    public void askedNotifications(boolean v) { put("asked_notif", v); }

    // ---- page state
    public String tasksQuery() { return sp.getString("tasks_query", ""); }
    public void tasksQuery(String v) { put("tasks_query", v); }
    public int statsPeriod() { return i("stats_period", 1); }
    public void statsPeriod(int v) { put("stats_period", v); }
    public boolean seenWelcome() { return b("seen_welcome", false); }
    public void seenWelcome(boolean v) { put("seen_welcome", v); }
    public boolean completedTodayOpen() { return b("today_done_open", false); }
    public void completedTodayOpen(boolean v) { put("today_done_open", v); }

    /** Changes when anything that needs a screen rebuild changes. */
    public String signature() {
        return theme() + "/" + accent() + "/" + font() + "/" + textSize() + "/" + compact() + "/" + weekStartsSunday();
    }
}
