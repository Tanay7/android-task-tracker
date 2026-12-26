package io.github.tanay7.tasks.data;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Settings, kept in one SharedPreferences file. */
public final class Prefs {

    public static final String FILE = "settings";

    public static final int THEME_SYSTEM = 0, THEME_LIGHT = 1, THEME_DARK = 2, THEME_BLACK = 3, THEME_MIDNIGHT = 4,
            THEME_SEPIA = 5, THEME_OFF_WHITE = 6, THEME_WALNUT = 11, THEME_HIGH_CONTRAST = 58;
    public static final int THEME_COUNT = 59;
    public static final int SIZE_DEFAULT = 1;

    /** Pages of the main screen. */
    public static final int TAB_TODAY = 0, TAB_TASKS = 1, TAB_BOARD = 2, TAB_CALENDAR = 3, TAB_STATS = 4, TAB_NOTES = 5;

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
    private void put(String k, String v) {
        if (v == null) sp.edit().remove(k).apply();
        else sp.edit().putString(k, v).apply();
    }
    private void put(String k, long v) { sp.edit().putLong(k, v).apply(); }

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
    /** Month, week, day or timeline. */
    public int calendarView() { return i("calendar_view", 0); }
    public void calendarView(int v) { put("calendar_view", v); }
    public int timelineZoom() { return i("timeline_zoom", 1); }
    public void timelineZoom(int v) { put("timeline_zoom", v); }
    /** Events of the phone's calendar next to the tasks (also needs Android's permission). */
    public boolean phoneCalendar() { return b("phone_calendar", false); }
    public void phoneCalendar(boolean v) { put("phone_calendar", v); }
    public boolean weekStartsSunday() { return b("week_sunday", false); }
    public void weekStartsSunday(boolean v) { put("week_sunday", v); }
    /** Minute of the day for reminders of tasks without a time. */
    public int reminderTime() { return i("remind_time", 9 * 60); }
    public void reminderTime(int v) { put("remind_time", v); }
    /** What is typed on the Notes page and not added yet (on this phone only). */
    /** The sign before prices: the phone's own currency unless another is chosen. */
    public String currency() {
        String s = sp.getString("currency", null);
        if (s != null) return s;
        try {
            return java.util.Currency.getInstance(java.util.Locale.getDefault()).getSymbol();
        } catch (RuntimeException e) {
            // a language without a country
            return "";
        }
    }
    public void currency(String v) { put("currency", v); }

    public String noteDrafts() { return sp.getString("note_drafts", ""); }
    public void noteDrafts(String v) { if (!v.equals(noteDrafts())) put("note_drafts", v); }
    /** A thought that was typed and not saved yet. */
    public String thoughtDraft() { return sp.getString("thought_draft", ""); }
    public void thoughtDraft(String v) { if (!v.equals(thoughtDraft())) put("thought_draft", v); }
    /** The drawing screen as it was left: colour, thickness, paper, and whether only a pen draws (-1: not known). */
    public String drawing() { return sp.getString("drawing", ""); }
    public void drawing(String v) { if (!v.equals(drawing())) put("drawing", v); }
    /** The Today page has a place to write down a thought. */
    public boolean thoughtsToday() { return b("today_thoughts", true); }
    public void thoughtsToday(boolean v) { put("today_thoughts", v); }
    /** The part of the Notes page that is shown. */
    public int notesPart() { return i("notes_part", 0); }
    public void notesPart(int v) { put("notes_part", v); }
    public boolean confirmDelete() { return b("confirm_delete", false); }
    public void confirmDelete(boolean v) { put("confirm_delete", v); }
    public boolean haptics() { return b("haptics", true); }
    /** The Board shows the priority matrix (urgent / important) instead of statuses. */
    public boolean boardMatrix() { return b("board_matrix", false); }
    public void boardMatrix(boolean v) { put("board_matrix", v); }

    // ---------------------------------------------------------------- app lock and privacy

    public boolean lockEnabled() { return sp.getString("pin_hash", null) != null; }
    public String pinHash() { return sp.getString("pin_hash", null); }
    public String pinSalt() { return sp.getString("pin_salt", ""); }
    public void setPin(String salt, String hash) {
        sp.edit().putString("pin_salt", salt).putString("pin_hash", hash).commit();
    }
    public void clearPin() {
        sp.edit().remove("pin_salt").remove("pin_hash").remove("biometric").commit();
    }
    /** Also unlock with a fingerprint, face or the phone's own screen lock. */
    public boolean biometric() { return b("biometric", false); }
    public void biometric(boolean v) { put("biometric", v); }
    /** Seconds the app may be away before it asks again (0 = every time). */
    public int lockDelay() { return i("lock_delay", 0); }
    public void lockDelay(int seconds) { put("lock_delay", seconds); }
    /** Hides the app in Recent apps and blocks screenshots. */
    public boolean secureScreen() { return b("secure_screen", false); }
    public void secureScreen(boolean v) { put("secure_screen", v); }
    /** Wrong PINs in a row, and until when the PIN pad waits after too many (not in backups). */
    public int pinFailures() { return i("pin_failures", 0); }
    public long pinBlockedUntil() { return sp.getLong("pin_blocked_until", 0); }
    public void setPinFailures(int failures, long blockedUntil) {
        sp.edit().putInt("pin_failures", failures).putLong("pin_blocked_until", blockedUntil).commit();
    }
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

    // ---- backups
    /** The folder for automatic backups (a document tree URI), or null. */
    public String backupFolder() { return sp.getString("backup_folder", null); }
    public void backupFolder(String v) { put("backup_folder", v); }
    /** Days between automatic backups: 0 (off), 1, 7 or 30. */
    public int backupDays() { return i("backup_days", 0); }
    public void backupDays(int v) { put("backup_days", v); }
    /** How many automatic backups the folder keeps. */
    public int backupKeep() { return Math.max(1, i("backup_keep", 3)); }
    public void backupKeep(int v) { put("backup_keep", v); }
    public boolean backupOnLeave() { return b("backup_on_leave", false); }
    public void backupOnLeave(boolean v) { put("backup_on_leave", v); }
    /** The password backups are encrypted with, or null. */
    public String backupPassword() { return sp.getString("backup_password", null); }
    public void backupPassword(String v) { put("backup_password", v); }
    public long lastBackup() { return sp.getLong("last_backup", 0); }
    public void lastBackup(long v) { put("last_backup", v); }
    /** When an automatic backup was last tried (to wait a while after one failed). */
    public long backupAttempt() { return sp.getLong("backup_attempt", 0); }
    public void backupAttempt(long v) { put("backup_attempt", v); }
    /** Why the last automatic backup failed, or null. */
    /** The automatic backup being written: still set when the app was stopped before it was complete. */
    public String backupUnfinished() { return sp.getString("backup_unfinished", null); }
    public void backupUnfinished(String v) { put("backup_unfinished", v); }

    public String backupError() { return sp.getString("backup_error", null); }
    public void backupError(String v) { put("backup_error", v); }
    /** Swiping a task: done, or another day. */
    public boolean swipe() { return b("swipe", true); }
    public void swipe(boolean v) { put("swipe", v); }

    /** The next hint of the Today page, and the day the last one was read. */
    public int tip() { return i("tip", 0); }
    public long tipDay() { return sp.getLong("tip_day", 0); }
    public void tip(int next, long day) { sp.edit().putInt("tip", next).putLong("tip_day", day).apply(); }
    /** The last day that "Plan my day" was gone through. */
    /** The first day of the last week looked back on. */
    public long reviewSeen() { return sp.getLong("review_seen", 0); }
    public void reviewSeen(long day) { put("review_seen", day); }
    /** Offers what similar tasks had when one is typed. */
    public boolean suggest() { return b("suggest", true); }
    public void suggest(boolean v) { put("suggest", v); }
    public long plannedDay() { return sp.getLong("planned_day", 0); }
    public void plannedDay(long day) { put("planned_day", day); }

    // ---- focus timer (lengths in minutes)
    public int focusWork() { return i("focus_work", 25); }
    public void focusWork(int v) { put("focus_work", v); }
    public int focusBreak() { return i("focus_break", 5); }
    public void focusBreak(int v) { put("focus_break", v); }
    public int focusLongBreak() { return i("focus_long_break", 15); }
    public void focusLongBreak(int v) { put("focus_long_break", v); }
    /** A long break after this many focus sessions. */
    public int focusRounds() { return i("focus_rounds", 4); }
    public void focusRounds(int v) { put("focus_rounds", v); }

    /** What the data and settings were at the last backup (see system.AutoBackup). */
    public String backupFingerprint() { return sp.getString("backup_fingerprint", ""); }
    public void backupFingerprint(String v) { put("backup_fingerprint", v); }

    // ---- what a backup carries

    /**
     * Every setting a backup carries, with its type ('i' whole number, 'b' yes/no, 's' text) and,
     * for numbers, the allowed range. Not in this list (so never in a backup): how things stand on
     * this phone (the last tab, the last backup and its error, permissions asked for).
     */
    private static final Object[][] SETTINGS = {
            // look
            {"theme", 'i', 0, THEME_COUNT - 1}, {"accent", 'i', 0, 51}, {"font", 's'}, {"text_size", 'i', 0, 4},
            {"compact", 'b'},
            // behaviour
            {"start_tab", 'i', 0, 5}, {"week_sunday", 'b'}, {"confirm_delete", 'b'}, {"haptics", 'b'}, {"swipe", 'b'}, {"today_thoughts", 'b'}, {"currency", 's'},
            {"board_cancelled", 'b'}, {"default_priority", 'i', 0, Model.P_URGENT}, {"trash_days", 'i', 0, 3650},
            // notifications
            {"remind_time", 'i', 0, 24 * 60 - 1}, {"digest", 'b'}, {"digest_time", 'i', 0, 24 * 60 - 1},
            // focus timer
            {"focus_work", 'i', 1, 180}, {"focus_break", 'i', 1, 60}, {"focus_long_break", 'i', 1, 120}, {"focus_rounds", 'i', 2, 12},
            // pages
            {"templates", 's'}, {"views", 's'}, {"tip", 'i', 0, 1000}, {"tasks_query", 's'}, {"board_matrix", 'b'}, {"notes_part", 'i', 0, 2}, {"stats_period", 'i', 0, 3}, {"today_done_open", 'b'}, {"seen_welcome", 'b'},
            // backups
            {"backup_folder", 's'}, {"backup_days", 'i', 0, 366}, {"backup_keep", 'i', 1, 30}, {"backup_on_leave", 'b'},
            {"backup_password", 's'},
            {"secure_screen", 'b'}, {"lock_delay", 'i', 0, 24 * 60 * 60}, {"biometric", 'b'}, {"pin_hash", 's'}, {"pin_salt", 's'}};

    /** Only in database backups (which are encrypted with it): never in the readable JSON backup. */
    private static final List<String> SECRET = Arrays.asList("backup_password", "pin_hash", "pin_salt");

    /** Change by just using the app: not worth a backup of their own. */
    public static final List<String> PAGE_STATE = Arrays.asList("tasks_query", "board_matrix", "notes_part", "stats_period", "today_done_open",
            "tip");

    /** These hold what the user made (with notes, so they can be long); the others are a word or two. */
    private static final List<String> LONG = Arrays.asList("templates", "views");

    /** The version of the settings in backups made now. */
    public static final int SETTINGS_VERSION = 1;

    /**
     * The settings a backup carries, as typed text ("i:3", "b:true", "s:inter"): every one that is
     * set, the secrets only {@code withSecrets}.
     */
    public Map<String, String> backedUp(boolean withSecrets) {
        Map<String, ?> all = sp.getAll();
        Map<String, String> out = new TreeMap<>();
        for (Object[] p : SETTINGS) {
            String key = (String) p[0];
            if (!withSecrets && SECRET.contains(key)) continue;
            Object v = all.get(key);
            char type = (Character) p[1];
            if (type == 'i' && v instanceof Integer) out.put(key, "i:" + v);
            else if (type == 'b' && v instanceof Boolean) out.put(key, "b:" + v);
            else if (type == 's' && v instanceof String) out.put(key, "s:" + v);
        }
        return out;
    }

    /**
     * Applies the settings of a backup ({@link #backedUp}): a setting the backup doesn't have
     * goes back to its default, so the result is the state the backup was made in. The secrets are
     * only touched {@code withSecrets}. A value of the wrong type, out of range or too long is
     * skipped (the setting stays as it is), so a damaged backup can't break the app.
     */
    public void restoreBackedUp(Map<String, String> values, boolean withSecrets) {
        SharedPreferences.Editor e = sp.edit();
        for (Object[] p : SETTINGS) {
            String key = (String) p[0];
            if (!withSecrets && SECRET.contains(key)) continue;
            String v = values.get(key);
            if (v == null) {
                e.remove(key);
                continue;
            }
            char type = (Character) p[1];
            if (v.length() < 2 || v.charAt(0) != type || v.charAt(1) != ':' || v.length() > (LONG.contains(key) ? 4_000_000 : 4000)) continue;
            String raw = v.substring(2);
            try {
                if (type == 'i') {
                    int n = Integer.parseInt(raw);
                    if (n >= (Integer) p[2] && n <= (Integer) p[3]) e.putInt(key, n);
                } else if (type == 'b') {
                    if (raw.equals("true") || raw.equals("false")) e.putBoolean(key, Boolean.parseBoolean(raw));
                } else {
                    e.putString(key, raw);
                }
            } catch (NumberFormatException ignored) {
                // stays as it is
            }
        }
        e.commit();
    }

    /** Changes when anything that needs a screen rebuild changes. */
    public String signature() {
        return theme() + "/" + accent() + "/" + font() + "/" + textSize() + "/" + compact() + "/" + weekStartsSunday();
    }
}
