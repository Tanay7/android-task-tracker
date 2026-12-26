package io.github.tanay7.tasks.data;

import java.util.ArrayList;
import java.util.List;

/** The things the app stores. Plain Java (no Android types) so the logic around them can be unit-tested. */
public final class Model {

    private Model() {}

    /** What a status means for counting: open, being worked on, waiting, finished or dropped. */
    public static final int KIND_TODO = 0, KIND_ACTIVE = 1, KIND_WAITING = 2, KIND_DONE = 3, KIND_CANCELLED = 4;
    public static final int KIND_COUNT = 5;

    public static final int P_NONE = 0, P_LOW = 1, P_MEDIUM = 2, P_HIGH = 3, P_URGENT = 4;
    public static final int PRIORITY_COUNT = 5;

    /** No date (epoch day) / no time (minute of the day). */
    public static final long NO_DATE = -1;
    public static final int NO_TIME = -1;

    /** Reminder offset meaning "remind_at is an absolute time" (or there is no reminder). */
    public static final int REMIND_ABSOLUTE = -1;

    public static boolean isClosed(int kind) {
        return kind == KIND_DONE || kind == KIND_CANCELLED;
    }

    public static final class Status {
        public long id;
        public String name = "";
        public int color;
        public int kind;
        public int position;

        public Status() {}

        public Status(long id, String name, int color, int kind, int position) {
            this.id = id;
            this.name = name;
            this.color = color;
            this.kind = kind;
            this.position = position;
        }
    }

    public static final class Project {
        public long id;
        public String name = "";
        public int color;
        public String emoji = "";
        public boolean archived;
        public int position;
    }

    public static final class Tag {
        public long id;
        public String name = "";
        public int color;
    }

    /** A photo or file attached to a task; the file is a copy kept by the app ({@link Attachments}). */
    public static final class Attachment {
        public long id;
        public long taskId;
        /** The note it belongs to instead, or 0. */
        public long noteId;
        /** The name it had when attached ("receipt.jpg"). */
        public String name = "";
        public String mime = "";
        /** The app's own file name, in {@link Attachments#dir}. */
        public String file = "";
        public long size;
        public long added;

        public boolean isImage() {
            return mime.startsWith("image/");
        }
    }

    public static final class Subtask {
        public long id;
        public long taskId;
        public String title = "";
        public boolean done;
        public int position;

        public Subtask copy() {
            Subtask s = new Subtask();
            s.id = id;
            s.taskId = taskId;
            s.title = title;
            s.done = done;
            s.position = position;
            return s;
        }
    }

    /** A line in a task's activity log. */
    public static final class Event {
        public static final int CREATED = 0, STATUS = 1, TIME = 2, RESTORED = 3, REPEATED = 4;
        public long id;
        public long taskId;
        public long at;
        public int kind;
        public String value = "";
    }

    public static final class Task {
        public long id;
        public String title = "";
        public String notes = "";
        public long statusId;
        public int priority = P_NONE;
        /** 0 = no project. */
        public long projectId;
        /** Epoch day or {@link #NO_DATE}. */
        public long due = NO_DATE;
        /** Minute of the day or {@link #NO_TIME}. */
        public int dueTime = NO_TIME;
        public long start = NO_DATE;
        /** Epoch millis, 0 = none. */
        public long remindAt;
        /** Minutes before the due time, or {@link #REMIND_ABSOLUTE}. */
        public int remindOffset = REMIND_ABSOLUTE;
        /** See {@link Recurrence}; empty = does not repeat. */
        public String repeat = "";
        /** Minutes. */
        public int estimate;
        /** Seconds of tracked time (not counting a running timer). */
        public long spent;
        /** Epoch millis the running timer started, 0 = not running. */
        public long timerStart;
        public long created;
        public long updated;
        /** Epoch millis it was finished (moved to a Done status), 0 = not finished. */
        public long completed;
        /** Epoch millis it was put in the trash, 0 = not deleted. */
        public long deleted;
        public boolean pinned;
        public int position;
        /** 0 = part of no goal. */
        public long goalId;
        /** The reminder rings like an alarm clock until it is stopped. */
        public boolean alarm;
        /** Minutes between reminders until the task is done; 0 = once, negative = stopped for this time. */
        public int nag;
        /** More reminders: minutes before the due time. */
        public List<Integer> reminders = new ArrayList<>();
        /** Custom fields ({@link Field}) by their id. */
        public java.util.Map<Long, String> fields = new java.util.TreeMap<>();

        // filled in by the repository when listing
        public List<Long> tagIds = new ArrayList<>();
        public int subTotal;
        public int subDone;
        /** How many files are attached. */
        public int attachments;
        /** The tasks this one waits on. */
        public List<Long> dependsOn = new ArrayList<>();
        /** Waits on a task that isn't finished or cancelled yet. */
        public boolean blocked;

        public boolean hasDue() {
            return due != NO_DATE;
        }

        public boolean repeats() {
            return repeat != null && !repeat.isEmpty();
        }

        /** Tracked seconds including a running timer. */
        public long spentNow(long now) {
            return spent + (timerStart > 0 ? Math.max(0, (now - timerStart) / 1000) : 0);
        }

        public Task copy() {
            Task t = new Task();
            t.id = id;
            t.title = title;
            t.notes = notes;
            t.statusId = statusId;
            t.priority = priority;
            t.projectId = projectId;
            t.due = due;
            t.dueTime = dueTime;
            t.start = start;
            t.remindAt = remindAt;
            t.remindOffset = remindOffset;
            t.repeat = repeat;
            t.estimate = estimate;
            t.spent = spent;
            t.timerStart = timerStart;
            t.created = created;
            t.updated = updated;
            t.completed = completed;
            t.deleted = deleted;
            t.pinned = pinned;
            t.position = position;
            t.goalId = goalId;
            t.alarm = alarm;
            t.nag = nag;
            t.reminders = new ArrayList<>(reminders);
            t.fields = new java.util.TreeMap<>(fields);
            t.tagIds = new ArrayList<>(tagIds);
            t.subTotal = subTotal;
            t.subDone = subDone;
            t.attachments = attachments;
            t.dependsOn = new ArrayList<>(dependsOn);
            t.blocked = blocked;
            return t;
        }
    }

    /** A checklist or a plain note of the Notes page. */
    public static final class Note {
        public long id;
        public String title = "";
        /** The text of a plain note. */
        public String body = "";
        /** {@link Notes#KIND_LIST} or {@link Notes#KIND_TEXT}. */
        public int kind;
        public boolean pinned;
        public long created, updated;
        /** 0 = none. */
        public int color;
        public String folder = "";
        /** Epoch millis it was put in the trash, 0 = not deleted. */
        public long deleted;
        /** Epoch millis, 0 = none. */
        public long remindAt;
        /** A checklist with a price (and quantity) for each item, and their total. */
        public boolean prices;
        /** Photos, drawings and files. */
        public final java.util.List<Attachment> files = new java.util.ArrayList<>();
        /** What a checklist holds: what is left, then what is ticked. */
        public final java.util.List<NoteItem> items = new java.util.ArrayList<>();

        /** The first picture: of a drawing, the drawing. */
        public Attachment picture() {
            for (Attachment a : files) if (a.isImage()) return a;
            return null;
        }

        public int done() {
            int n = 0;
            for (NoteItem i : items) if (i.done()) n++;
            return n;
        }
    }

    public static final class NoteItem {
        public long id, noteId;
        public String title = "";
        public int position;
        /** When it was ticked, or 0. */
        public long doneAt;
        public double qty = 1, price;
        /** Epoch millis, 0 = none. */
        public long remindAt;

        public double cost() {
            return qty * price;
        }

        public boolean done() {
            return doneAt > 0;
        }
    }

    /** Something big, reached with the tasks linked to it. */
    public static final class Goal {
        public long id;
        public String name = "", emoji = "", notes = "";
        public int color;
        /** Epoch day or {@link #NO_DATE}. */
        public long target = NO_DATE;
        public long doneAt, created;
        /** Its tasks (not the cancelled ones), and how many of them are finished. */
        public int total, done;

        public float progress() {
            return doneAt > 0 ? 1 : total == 0 ? 0 : done / (float) total;
        }
    }

    public static final class Habit {
        public long id;
        public String name = "", emoji = "";
        public int color;
        /** The days it is for: bit 0 is Monday, bit 6 Sunday. */
        public int days = 127;
        /** How many times a day. */
        public int target = 1;
        /** Minute of the day of its reminder, or -1. */
        public int remind = -1;
        public boolean archived;
        public long created;
        /** How often on each epoch day. */
        public final java.util.TreeMap<Long, Integer> log = new java.util.TreeMap<>();
    }

    /** A field of one's own on every task. */
    public static final class Field {
        public static final int TEXT = 0, NUMBER = 1, MONEY = 2, PHONE = 3, LINK = 4;
        public long id;
        public String name = "";
        public int kind;
    }
}
