package io.github.tanay7.tasks.system;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import io.github.tanay7.tasks.data.Prefs;
import io.github.tanay7.tasks.data.Repo;

/**
 * The events of the calendars on the phone, read only, to see them next to the tasks. Off until it is
 * switched on; nothing of them is stored or backed up.
 */
public final class PhoneCalendar {

    private PhoneCalendar() {}

    private static final ExecutorService READER = Executors.newSingleThreadExecutor();

    public static final class Event {
        public long id, begin, end;
        public String title = "", place = "";
        public int color;
        public boolean allDay;
        /** Epoch days, both included. */
        public long first, last;
        /** Minutes of the first and of the last day. */
        int from, to;

        public boolean on(long day) {
            return day >= first && day <= last;
        }

        /** Where it starts on this day. */
        public int start(long day) {
            return day == first ? from : 0;
        }

        public int end(long day) {
            return day == last ? to : 24 * 60;
        }

        String key() {
            return id + "/" + begin + "/" + end + "/" + title + "/" + color;
        }
    }

    public static boolean allowed(Context c) {
        return c.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED;
    }

    public static boolean on(Context c) {
        return new Prefs(c).phoneCalendar() && allowed(c);
    }

    /** Reads in the background; {@code done} runs on the main thread. */
    public static void load(Context c, long from, long to, Consumer<List<Event>> done) {
        Context app = c.getApplicationContext();
        READER.execute(() -> {
            List<Event> events = read(app, from, to);
            new Handler(Looper.getMainLooper()).post(() -> done.accept(events));
        });
    }

    /** For tests: what was asked for has been read. */
    public static void waitForIt() throws Exception {
        READER.submit(() -> {}).get();
    }

    /** The events of these days in time order (all-day ones first); empty when they can't be read. */
    static List<Event> read(Context c, long from, long to) {
        List<Event> out = new ArrayList<>();
        Uri.Builder uri = CalendarContract.Instances.CONTENT_URI.buildUpon();
        // all-day events are in UTC: a day more on either side
        ContentUris.appendId(uri, Repo.millis(LocalDate.ofEpochDay(from - 1), 0));
        ContentUris.appendId(uri, Repo.millis(LocalDate.ofEpochDay(to + 2), 0));
        String[] columns = {CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY, CalendarContract.Instances.DISPLAY_COLOR,
                CalendarContract.Instances.EVENT_LOCATION};
        // the calendars shown in the calendar app, without invitations that were declined
        String where = CalendarContract.Instances.VISIBLE + "=1 AND (" + CalendarContract.Instances.SELF_ATTENDEE_STATUS + " IS NULL OR "
                + CalendarContract.Instances.SELF_ATTENDEE_STATUS + "!=" + CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED + ")";
        try (Cursor q = c.getContentResolver().query(uri.build(), columns, where, null, CalendarContract.Instances.BEGIN)) {
            while (q != null && q.moveToNext()) {
                Event e = new Event();
                e.id = q.getLong(0);
                e.title = q.getString(1) == null ? "" : q.getString(1);
                e.begin = q.getLong(2);
                e.end = Math.max(e.begin, q.getLong(3));
                e.allDay = q.getInt(4) != 0;
                e.color = q.getInt(5) | 0xFF000000;
                e.place = q.getString(6) == null ? "" : q.getString(6);
                place(e);
                if (e.last >= from && e.first <= to) out.add(e);
            }
        } catch (RuntimeException e) {
            // no calendar on this phone, or the permission was just taken away
            return Collections.emptyList();
        }
        out.sort((x, y) -> x.allDay != y.allDay ? x.allDay ? -1 : 1 : Long.compare(x.begin, y.begin));
        return out;
    }

    private static void place(Event e) {
        ZoneId zone = e.allDay ? ZoneOffset.UTC : ZoneId.systemDefault();
        LocalDateTime a = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.begin), zone);
        LocalDateTime b = LocalDateTime.ofInstant(Instant.ofEpochMilli(e.end), zone);
        e.first = a.toLocalDate().toEpochDay();
        e.from = a.getHour() * 60 + a.getMinute();
        e.last = b.toLocalDate().toEpochDay();
        e.to = b.getHour() * 60 + b.getMinute();
        if (e.to == 0 && e.last > e.first) {
            // until midnight: not on the next day
            e.last--;
            e.to = 24 * 60;
        }
    }

    public static boolean same(List<Event> a, List<Event> b) {
        if (a.size() != b.size()) return false;
        for (int i = 0; i < a.size(); i++) if (!a.get(i).key().equals(b.get(i).key())) return false;
        return true;
    }

    /** Shows it in the phone's calendar app. */
    public static Intent open(Event e) {
        return new Intent(Intent.ACTION_VIEW, ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, e.begin).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, e.end);
    }
}
