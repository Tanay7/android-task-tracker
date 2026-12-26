# Changelog

What changed in each version, newest first. A new version installs over an older one and keeps all data. A backup
restores in the same version or a newer one. It doesn't in an older one if the database has changed since (see the
*database* lines), or if it has a password and the older one is before 2.2.1.

## 2.2.1 (26 December 2026)

- **Large backups can be restored.** Files over 200 MB were made but then refused. Now only the free storage counts.
- **Password-protected backups with many photos** no longer need much memory, which could make them fail.
- Automatic backups with many photos can finish after you leave the app. Before, Android could freeze them half-way.
- A restore checks the whole file before it replaces anything, shows how far it is, and can be cancelled until then.
  Incomplete files are noticed, and too little free storage is said.
- Backups from all earlier versions still restore. *New password-protected backups need this version or a newer one.*

## 2.2.0 (26 December 2026)

- **Thoughts**: a place for whatever comes up during the day, on the Notes page and on Today. They are kept by day, with
  stars, `#words`, search and a look back at older ones. A thought can become a task, items on a checklist or a note, and
  can remind you.
- A Quick Settings button and an app shortcut to write a thought down over any app.
- **Drawings**: sheets to draw or write on with a finger or a stylus, with a pen, highlighter, eraser, shapes, four kinds
  of paper and zoom. They save themselves and can be gone on with later.
- For a stylus: wider lines when pressed harder, the pen's button erases, and the hand can rest on the screen.
- Thoughts are in the weekly review, and in the PDF and CSV exports. Thoughts and drawings are in the search and the trash.

## 2.1.0 (25 December 2026)

- **How to use**: a guide in the app with steps, worked examples and tips, and a search over all of it. Examples for quick
  add and the search can be tried with one tap.
- A **?** on other screens opens the topic about that screen.

## 2.0.0 (25 December 2026)

- **Habits** with streaks and a heatmap, and **goals** with linked tasks.
- **Calendar**: a week view, a day planner by the hour, a timeline, and the phone's own events next to the tasks.
- **Reminders**: several for one task, like an alarm, and again until done.
- **Smart features**: suggestions from past tasks, automatic rules, own fields, a weekly review, and one search for
  everything.
- **Print, PDF and CSV** for tasks, notes, habits, goals and the weekly review.
- **Notes**: colours, folders, prices with a total, reminders, photos and drawings, a trash, and a widget.
- New permissions: `USE_FULL_SCREEN_INTENT` for alarm-style reminders and `READ_CALENDAR` (optional).
- *Database 5.*

## 1.5.0 (24 December 2026)

- **Notes page**: quick checklists for small things, and plain notes that save themselves.
- **Save to Notes** in other apps' Share, and in the menu on selected text.
- *Database 4.*

## 1.4.0 (24 December 2026)

- **Swipe** a task right to finish it, or left for another day.
- **Quick add** has buttons and suggestions, takes pasted lists, and opens from any app.
- **Plan my day**, **saved views** and a daily tip.
- Long lists open fast. Only the next 100 reminders hold an alarm, and the others follow.
- Bigger buttons, and a restore no longer skips long templates.

## 1.3.0 (9 December 2026)

- **Search operators** such as `#tag`, `due:week` and `is:blocked`.
- **Dependencies**, the **priority matrix**, **templates** and the **focus timer**.
- **Calendar export** (`.ics`).
- **App lock** with a PIN, fingerprint or face, and *Hide in Recent apps*.
- **Problem reports**, kept on the phone.
- New permission: `USE_BIOMETRIC` for the app lock.
- *Database 3.*

## 1.2.0 (7 December 2026)

- **Attachments**: photos and files on tasks.
- Backups are `.zip` files with the attached files in them. Older `.db` backups still restore.
- *Database 2.*

## 1.1.1 (3 December 2026)

- "Built by Tanay C" in Settings → About.

## 1.1.0 (3 December 2026)

- **Backup and restore** as a file: by hand or automatic, to a folder you choose, with an optional password.

## 1.0.0 (3 December 2026)

- The first version: Today, Tasks, Board, Calendar and Stats, custom statuses, projects, tags, subtasks, repeating tasks,
  reminders, time tracking, statistics, a home-screen widget and the 59 themes of Budget Tracker.
- *Database 1.*
