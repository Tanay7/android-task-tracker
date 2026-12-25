package io.github.tanay7.tasks.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Insets;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.WindowInsets;
import android.widget.Toast;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

import io.github.tanay7.tasks.R;
import io.github.tanay7.tasks.data.Model;
import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Recurrence;

/** Small helpers shared by all screens: sizes, insets, and how dates, times and names are written. */
final class Ui {

    private Ui() {}

    static int dp(Context c, float dp) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, c.getResources().getDisplayMetrics()));
    }

    static void toast(Context c, CharSequence text) {
        Toast.makeText(c, text, Toast.LENGTH_LONG).show();
    }

    static void confirm(Context c, String title, String message, String ok, final Runnable onOk) {
        BaseActivity.show(new AlertDialog.Builder(c)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(ok, (d, w) -> onOk.run())
                .setNegativeButton(android.R.string.cancel, null));
    }

    static void tick(View v) {
        if (v != null && new Prefs(v.getContext()).haptics()) v.performHapticFeedback(HapticFeedbackConstants.CONFIRM);
    }

    /** Width of the window in dp (changes with folding, split screen, rotating, resizing). */
    static int widthDp(Context c) {
        return c.getResources().getConfiguration().screenWidthDp;
    }

    // ---------------------------------------------------------------- edge to edge

    /** Keeps a full-width bar or list to a readable width on big screens (by adding side padding). */
    static void limitWidth(final View v, final int maxDp) {
        if (v == null) return;
        final int baseL = v.getPaddingLeft(), baseR = v.getPaddingRight();
        // right from the first layout for what is as wide as the window; the listener is for the rest
        int first = Math.max(0, (dp(v.getContext(), widthDp(v.getContext())) - baseL - baseR - dp(v.getContext(), maxDp)) / 2);
        if (first > 0) v.setPadding(baseL + first, v.getPaddingTop(), baseR + first, v.getPaddingBottom());
        v.addOnLayoutChangeListener((view, l, t, r, b, ol, ot, or, ob) -> {
            int max = dp(view.getContext(), maxDp);
            int extra = Math.max(0, (r - l - baseL - baseR - max) / 2);
            if (view.getPaddingLeft() != baseL + extra) {
                view.setPadding(baseL + extra, view.getPaddingTop(), baseR + extra, view.getPaddingBottom());
            }
        });
    }

    /** Android 15 and later always draw the app behind the system bars. */
    @SuppressWarnings("deprecation")
    static void edgeToEdge(Activity a) {
        a.getWindow().setDecorFitsSystemWindows(false);
    }

    /**
     * Pads {@code top} below the status bar, {@code bottom} above the navigation bar and keyboard,
     * and {@code root} away from side bars and cutouts. Any of top and bottom may be null.
     */
    static void applyInsets(View root, final View top, final View bottom) {
        final int rootL = root.getPaddingLeft(), rootR = root.getPaddingRight();
        final int topT = top == null ? 0 : top.getPaddingTop();
        final int bottomB = bottom == null ? 0 : bottom.getPaddingBottom();
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsets.Type.ime());
            v.setPadding(rootL + bars.left, v.getPaddingTop(), rootR + bars.right, v.getPaddingBottom());
            if (top != null) top.setPadding(top.getPaddingLeft(), topT + bars.top, top.getPaddingRight(), top.getPaddingBottom());
            if (bottom != null) {
                bottom.setPadding(bottom.getPaddingLeft(), bottom.getPaddingTop(), bottom.getPaddingRight(),
                        bottomB + Math.max(bars.bottom, ime.bottom));
            }
            return insets;
        });
        root.requestApplyInsets();
    }

    // ---------------------------------------------------------------- dates and times

    static LocalDate today() {
        return LocalDate.now();
    }

    static DayOfWeek weekStart(Context c) {
        return new Prefs(c).weekStartsSunday() ? DayOfWeek.SUNDAY : DayOfWeek.MONDAY;
    }

    /** "Today", "Tomorrow", "Yesterday", "Friday" (this coming week), "Fri, 5 Dec" or "5 Dec 2027". */
    static String day(Context c, long epochDay) {
        LocalDate today = today();
        long diff = epochDay - today.toEpochDay();
        LocalDate d = LocalDate.ofEpochDay(epochDay);
        if (diff == 0) return c.getString(R.string.today);
        if (diff == 1) return c.getString(R.string.tomorrow);
        if (diff == -1) return c.getString(R.string.yesterday);
        if (diff > 1 && diff < 7) return d.getDayOfWeek().getDisplayName(TextStyle.FULL, Locale.getDefault());
        if (d.getYear() == today.getYear()) return d.format(DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()));
        return d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()));
    }

    /** "Friday, 5 December 2026" */
    static String longDay(long epochDay) {
        return LocalDate.ofEpochDay(epochDay).format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.getDefault()));
    }

    /** "December 2026" */
    static String monthYear(LocalDate d) {
        return d.format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()));
    }

    /** "9:30 AM" or "09:30", as the phone is set. */
    static String time(Context c, int minute) {
        java.time.LocalTime t = java.time.LocalTime.of(minute / 60, minute % 60);
        String pattern = DateFormat.is24HourFormat(c) ? "HH:mm" : "h:mm a";
        return t.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()));
    }

    static String dateTime(Context c, long millis) {
        java.time.LocalDateTime t = io.github.tanay7.tasks.data.Repo.dateTime(millis);
        return day(c, t.toLocalDate().toEpochDay()) + ", " + time(c, t.getHour() * 60 + t.getMinute());
    }

    /** "Today, 9:30 AM" / "Fri, 5 Dec" */
    static String due(Context c, Model.Task t) {
        if (!t.hasDue()) return "";
        String s = day(c, t.due);
        return t.dueTime >= 0 ? s + ", " + time(c, t.dueTime) : s;
    }

    /** "1h 25m", "45m", "0m". */
    static String duration(Context c, long seconds) {
        long m = seconds / 60;
        if (m < 60) return c.getString(R.string.duration_m, m);
        long h = m / 60;
        return m % 60 == 0 ? c.getString(R.string.duration_h, h) : c.getString(R.string.duration_hm, h, m % 60);
    }

    /** "1:05:09" for a running timer. */
    static String clock(long seconds) {
        return String.format(Locale.getDefault(), "%d:%02d:%02d", seconds / 3600, (seconds / 60) % 60, seconds % 60);
    }

    static String ago(long millis) {
        return android.text.format.DateUtils.getRelativeTimeSpanString(millis, System.currentTimeMillis(),
                android.text.format.DateUtils.MINUTE_IN_MILLIS).toString();
    }

    static String percent(float fraction) {
        return String.format(Locale.getDefault(), "%.0f%%", fraction * 100);
    }

    static String greeting(Context c) {
        int hour = java.time.LocalTime.now().getHour();
        return c.getString(hour < 5 ? R.string.good_evening : hour < 12 ? R.string.good_morning
                : hour < 18 ? R.string.good_afternoon : R.string.good_evening);
    }

    static String weekdayShort(DayOfWeek d) {
        return d.getDisplayName(TextStyle.SHORT, Locale.getDefault());
    }

    static String weekdayNarrow(DayOfWeek d) {
        return d.getDisplayName(TextStyle.NARROW, Locale.getDefault());
    }

    // ---------------------------------------------------------------- names and colours

    static final int[] PRIORITY_NAMES = {R.string.priority_none, R.string.priority_low, R.string.priority_medium,
            R.string.priority_high, R.string.priority_urgent};

    static String priority(Context c, int p) {
        return c.getString(PRIORITY_NAMES[Math.max(0, Math.min(PRIORITY_NAMES.length - 1, p))]);
    }

    static String[] priorities(Context c) {
        String[] s = new String[PRIORITY_NAMES.length];
        for (int i = 0; i < s.length; i++) s[i] = c.getString(PRIORITY_NAMES[i]);
        return s;
    }

    static int priorityColor(Context c, int p) {
        switch (p) {
            case Model.P_URGENT: return c.getColor(R.color.danger);
            case Model.P_HIGH: return Appearance.ink(0xFFF97316);
            case Model.P_MEDIUM: return c.getColor(R.color.warning);
            case Model.P_LOW: return c.getColor(R.color.info);
            default: return c.getColor(R.color.text3);
        }
    }

    static final int[] KIND_NAMES = {R.string.kind_todo, R.string.kind_active, R.string.kind_waiting,
            R.string.kind_done, R.string.kind_cancelled};

    static String kind(Context c, int kind) {
        return c.getString(KIND_NAMES[Math.max(0, Math.min(KIND_NAMES.length - 1, kind))]);
    }

    /** "Every day", "Every 2 weeks on Mon, Thu", "Every month on the 31st", "… after finishing". */
    static String repeat(Context c, String rule) {
        Recurrence.Rule r = Recurrence.parse(rule);
        if (r == null) return c.getString(R.string.repeat_none);
        String s;
        switch (r.unit) {
            case Recurrence.DAILY:
                s = r.interval == 1 ? c.getString(R.string.repeat_daily) : c.getString(R.string.repeat_every_n_days, r.interval);
                break;
            case Recurrence.WEEKLY: {
                int mask = r.extra & 0x7F;
                if (mask == Recurrence.WEEKDAYS && r.interval == 1) {
                    s = c.getString(R.string.repeat_weekdays);
                    break;
                }
                s = r.interval == 1 ? c.getString(R.string.repeat_weekly) : c.getString(R.string.repeat_every_n_weeks, r.interval);
                if (mask != 0) {
                    StringBuilder days = new StringBuilder();
                    for (int d = 1; d <= 7; d++) {
                        if ((mask & (1 << (d - 1))) == 0) continue;
                        if (days.length() > 0) days.append(", ");
                        days.append(weekdayShort(DayOfWeek.of(d)));
                    }
                    s = c.getString(R.string.repeat_on, s, days);
                }
                break;
            }
            case Recurrence.MONTHLY:
                s = r.interval == 1 ? c.getString(R.string.repeat_monthly) : c.getString(R.string.repeat_every_n_months, r.interval);
                if (r.extra == 31) s = c.getString(R.string.repeat_on, s, c.getString(R.string.repeat_last_day));
                else if (r.extra > 0) s = c.getString(R.string.repeat_on_day, s, r.extra);
                break;
            default:
                s = r.interval == 1 ? c.getString(R.string.repeat_yearly) : c.getString(R.string.repeat_every_n_years, r.interval);
                break;
        }
        return r.after ? c.getString(R.string.repeat_after_done, s) : s;
    }

    /** A colour with an alpha (0–255). */
    /** An amount in the currency chosen in Settings, without needless decimals. */
    static String money(Context c, double amount) {
        java.text.NumberFormat f = java.text.NumberFormat.getNumberInstance();
        boolean whole = Math.abs(amount - Math.rint(amount)) < 0.005;
        f.setMinimumFractionDigits(whole ? 0 : 2);
        f.setMaximumFractionDigits(whole ? 0 : 2);
        String symbol = new io.github.tanay7.tasks.data.Prefs(c).currency();
        return symbol.length() > 1 ? symbol + " " + f.format(amount) : symbol + f.format(amount);
    }

    /** A card in a light shade of a colour (0 for a plain card). */
    static void tintCard(View card, int color) {
        Context c = card.getContext();
        card.setBackgroundResource(R.drawable.bg_card);
        if (color == 0) return;
        android.graphics.drawable.GradientDrawable d = (android.graphics.drawable.GradientDrawable) card.getBackground().mutate();
        int ink = Appearance.ink(color), base = c.getColor(R.color.surface);
        d.setColor(mix(base, ink, 0.16f));
        d.setStroke(dp(c, 1), mix(base, ink, 0.45f));
    }

    static int mix(int a, int b, float part) {
        return android.graphics.Color.rgb(Math.round(android.graphics.Color.red(a) * (1 - part) + android.graphics.Color.red(b) * part),
                Math.round(android.graphics.Color.green(a) * (1 - part) + android.graphics.Color.green(b) * part),
                Math.round(android.graphics.Color.blue(a) * (1 - part) + android.graphics.Color.blue(b) * part));
    }

    static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    /** Black or white, whichever reads better on the colour. */
    static int onColor(int color) {
        double l = 0.299 * ((color >> 16) & 0xFF) + 0.587 * ((color >> 8) & 0xFF) + 0.114 * (color & 0xFF);
        return l > 160 ? 0xFF111827 : 0xFFFFFFFF;
    }

    /** Colours offered for statuses, projects and tags. */
    static final int[] PALETTE = {0xFF64748B, 0xFF2F6BFF, 0xFF4F46E5, 0xFF7C3AED, 0xFFC026D3, 0xFFDB2777,
            0xFFE11D48, 0xFFEA580C, 0xFFD97706, 0xFFCA8A04, 0xFF65A30D, 0xFF12A150, 0xFF059669, 0xFF0D9488,
            0xFF0891B2, 0xFF0284C7, 0xFF92400E, 0xFF9CA3AF};
}
