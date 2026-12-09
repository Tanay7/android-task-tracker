package io.github.tanay7.tasks.data;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;

/**
 * A calendar file (iCalendar, RFC 5545) of the open tasks that have a due date, for any calendar
 * app: one event per task, all day or at its time (as long as its estimate, else half an hour),
 * with its reminder as an alarm. Each event keeps the same UID, so importing again updates it.
 */
public final class Ics {

    private Ics() {}

    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final DateTimeFormatter UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").withZone(ZoneOffset.UTC);

    /** Writes the file; returns how many tasks are in it. */
    public static int write(Repo repo, OutputStream out, long now, ZoneId zone) throws IOException {
        StringBuilder b = new StringBuilder();
        line(b, "BEGIN:VCALENDAR");
        line(b, "VERSION:2.0");
        line(b, "PRODID:-//Tanay C//Task Tracker//EN");
        line(b, "CALSCALE:GREGORIAN");
        line(b, "METHOD:PUBLISH");
        int n = 0;
        for (Model.Task t : repo.tasks()) {
            if (!t.hasDue() || Model.isClosed(repo.kind(t.statusId))) continue;
            event(b, repo, t, now, zone);
            n++;
        }
        line(b, "END:VCALENDAR");
        out.write(b.toString().getBytes(StandardCharsets.UTF_8));
        out.flush();
        return n;
    }

    private static void event(StringBuilder b, Repo repo, Model.Task t, long now, ZoneId zone) {
        line(b, "BEGIN:VEVENT");
        line(b, "UID:task-" + t.id + "-" + t.created + "@tasktracker.tanay7.github.io");
        line(b, "DTSTAMP:" + UTC.format(Instant.ofEpochMilli(now)));
        LocalDate day = LocalDate.ofEpochDay(t.due);
        if (t.dueTime >= 0) {
            Instant start = day.atTime(LocalTime.of(t.dueTime / 60, t.dueTime % 60)).atZone(zone).toInstant();
            long minutes = t.estimate > 0 ? t.estimate : 30;
            line(b, "DTSTART:" + UTC.format(start));
            line(b, "DTEND:" + UTC.format(start.plusSeconds(minutes * 60)));
        } else {
            line(b, "DTSTART;VALUE=DATE:" + DAY.format(day));
            line(b, "DTEND;VALUE=DATE:" + DAY.format(day.plusDays(1)));
            line(b, "TRANSP:TRANSPARENT");
        }
        line(b, "SUMMARY:" + text(t.title));
        StringBuilder about = new StringBuilder();
        Model.Status status = repo.status(t.statusId);
        if (status != null) about.append(status.name);
        Model.Project p = repo.project(t.projectId);
        if (p != null) about.append(" · ").append(p.name);
        if (t.subTotal > 0) about.append(" · ").append(t.subDone).append('/').append(t.subTotal);
        if (!t.notes.isEmpty()) about.append("\n\n").append(t.notes);
        line(b, "DESCRIPTION:" + text(about.toString()));
        StringBuilder tags = new StringBuilder();
        for (Long id : t.tagIds) {
            Model.Tag tag = repo.tag(id);
            if (tag == null) continue;
            if (tags.length() > 0) tags.append(',');
            tags.append(text(tag.name));
        }
        if (tags.length() > 0) line(b, "CATEGORIES:" + tags);
        if (t.priority > Model.P_NONE) line(b, "PRIORITY:" + (9 - 2 * Math.min(Model.P_URGENT, t.priority)));
        long remind = repo.remindTime(t);
        if (remind > 0) {
            line(b, "BEGIN:VALARM");
            line(b, "ACTION:DISPLAY");
            line(b, "DESCRIPTION:" + text(t.title));
            line(b, "TRIGGER;VALUE=DATE-TIME:" + UTC.format(Instant.ofEpochMilli(remind)));
            line(b, "END:VALARM");
        }
        line(b, "END:VEVENT");
    }

    /** Escapes text: backslash, semicolon, comma and new lines. */
    static String text(String s) {
        StringBuilder b = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '\\': b.append("\\\\"); break;
                case ';': b.append("\\;"); break;
                case ',': b.append("\\,"); break;
                case '\n': b.append("\\n"); break;
                case '\r': break;
                default: b.append(ch);
            }
        }
        return b.toString();
    }

    /** Adds a line, folded at 75 bytes (never inside a character), ended with CRLF. */
    static void line(StringBuilder b, String s) {
        int bytes = 0;
        for (int i = 0; i < s.length(); ) {
            int cp = s.codePointAt(i);
            int size = cp < 0x80 ? 1 : cp < 0x800 ? 2 : cp < 0x10000 ? 3 : 4;
            if (bytes + size > 75) {
                b.append("\r\n ");
                bytes = 1;
            }
            b.appendCodePoint(cp);
            bytes += size;
            i += Character.charCount(cp);
        }
        b.append("\r\n");
    }
}
