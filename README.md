# Task Tracker

A feature-rich, fully offline task tracker for **Android 16 and Android 17**. It has custom statuses on a board,
completion rates and statistics, reminders, repeating tasks, subtasks, attached photos and files, and time tracking.
A **Notes** page holds checklists and notes, the **thoughts** of the day, and **drawings**. **Habits** and **goals** have their own screens, and the
calendar has a week view, a day planner and a timeline. You can swipe tasks, add them from any app, and plan your day
one task at a time. For power users it adds automatic rules, your own fields, search operators, saved views, task
dependencies, a priority matrix, templates, a focus timer, a weekly review, PDF, print and spreadsheet export, and an app
lock. It also has password-protected and automatic backups, and the 59 background themes of
Budget Tracker.

There's no account, no internet permission and no tracking. Your tasks stay on the device unless you back them up
or export them yourself.

![Today, Tasks, Notes, Board, Calendar and Stats on a phone](docs/phone.png)

**More to read**

| | |
|---|---|
| [How to use it, in full](docs/guide.md) | the app's own guide: 55 topics with steps and examples |
| [When something doesn't work](docs/guide.md#trouble) | reminders that don't come, a forgotten PIN, and more |
| [Changelog](CHANGELOG.md) | what changed in each version (the latest is 2.2.1) |
| [Data and backup files](docs/data-and-backups.md) | what is in a backup, and how to open one without the app |
| [Working on the app](docs/development.md) | how the code is put together, common changes, and releases |

**On this page**

- [First steps](#first-steps)
- [How to use it](#how-to-use-it)
- [Features](#features)
- [Notes and checklists](#notes-and-checklists)
- [Thoughts and drawings](#thoughts-and-drawings)
- [Habits and goals](#habits-and-goals)
- [Calendar views](#calendar-views)
- [Smart features](#smart-features)
- [Print, PDF and spreadsheets](#print-pdf-and-spreadsheets)
- [Advanced features](#advanced-features)
- [Attachments](#attachments)
- [Backup and restore](#backup-and-restore)
- [Limits](#limits)
- [Every screen size](#every-screen-size)
- [Android 16 and 17](#android-16-and-17)
- [Privacy and permissions](#privacy-and-permissions)
- [Install](#install)
- [Building](#building)
- [Tests](#tests)
- [Project layout](#project-layout)

## First steps

1. [Install](#install) the app and open it. **Add sample tasks** on the empty **Today** page gives you something to try
   things on.
2. Tap **+** and write a task the way you'd say it: `Call mum tomorrow 6pm`. The buttons under the text show the day and
   time it understood. Tap **Add**.
3. Tap the circle in front of a task to finish it. **Undo** is at the bottom for a few seconds.
4. Write small things without a day (*buy a pen*) on the **Notes** page instead. **Thoughts** and **Drawings** are there
   too, in the switch at the top.
5. Under **Settings → Backup & restore**, choose a folder for automatic backups. The app never goes online, so a backup is
   the only copy of your data if the phone is lost.

The six pages are at the bottom (at the side on a tablet). Most things can be held for more choices, and the squares on
**Today** lead to habits, goals, the weekly review and the guide.

## How to use it

![The guide: its topics, quick add, worked examples and the search commands](docs/guide.png)

The app explains itself. **Settings → How to use** (also behind the squares on **Today**, and on the first page of an
empty app) is a guide with 55 topics. Each one has numbered steps, worked examples and tips:
- **Try it**: an example for quick add or for the search opens with one tap, on your own tasks. Nothing is added until
  you say so.
- **Real examples, start to finish**: monthly bills, a shopping list with a budget, an exam, a project at work, a
  medicine, waiting for an answer, and a messy Monday.
- **Every word quick add knows** and **every search command**, in full.
- **Search** finds the topic and jumps to the line. Each topic has a button that opens what it is about, and leads on to
  related topics.
- The **?** on habits, goals, rules, backup, printing and other screens opens the topic about that screen.
- **When something doesn't work**: reminders that don't come, a forgotten PIN, and other quick answers.

It can also be [read here](docs/guide.md), without the app. The names of buttons in it come from the app's own strings, and
the tests run its examples, so it says what the app really does.

## Features

### Planning
- **Today** shows:
  - a greeting with today's completion ring
  - counts of tasks due, overdue, done today, and your streak
  - overdue tasks, with *Move to today*
  - tasks due today, pinned tasks and work in progress
  - the next 7 days
  - running timers, with live clocks
  - today's habits, to tick off
  - **Plan my day** (see [below](#plan-my-day)), and one short tip a day until you've seen them all
- **Tasks**:
  - search, with operators such as `#tag`, `!high`, `due:today` and `is:blocked` (see
    [Search operators](#search-operators))
  - filters by status, project, tag, priority and due date
  - seven sort orders
  - grouping by status, project, due date or priority
  - a completion bar for what's shown
  - **saved views** (see [Saved views](#saved-views))
- **Notes**: quick checklists and plain notes, for things too small for a task (see
  [Notes and checklists](#notes-and-checklists))
- **Board**:
  - one column per status
  - drag cards between columns, or use the ⋯ menu
  - filter by project
  - add a task straight into a column
  - or a **priority matrix** (see [Priority matrix](#priority-matrix))
- **Calendar**:
  - month, week, day and timeline (see [Calendar views](#calendar-views))
  - the month has dots, or task titles on wide screens
  - the chosen day's tasks and progress
  - add a task to any day
- **Swipe a task** right to finish it, or left to move it to another day. Both can be undone, and swiping can be
  turned off in Settings.
- **Quick add** understands plain text, and works [from other apps](#add-from-any-app) too. Examples:
  - `Call mum tomorrow 6pm #family !high`
  - `Gym every mon and thu 7am +Health`
  - `Pay rent monthly`
  - `Report fri 5pm`
  - `in 2 weeks`, `dec 24`, `every 3 days`
  - `!1` to `!4` for priority

  The buttons under the text show what it picked up. Tap them to set the date, time, priority, project, tags or
  repeat instead of typing. Typing `#`, `+` or `!` suggests your tags, projects and priorities. The keyboard's
  *Done* adds the task and stays open for the next one. Paste a list to add a task for each line, or one task with a
  checklist.
- **Select several tasks** with a long press, then finish, move, re-date, re-prioritise, tag, pin or delete them all at
  once. You can undo every change from the snackbar.

### Tasks
- **Fields**: title, notes, status, priority (none to urgent), project, tags, due date and time, start date,
  estimate, goal and pin, and [fields of your own](#own-fields).
- **Waiting on**: a task can wait on other tasks, and shows as blocked until they're finished (see
  [Dependencies](#dependencies)).
- **Templates**: save a task with its subtasks as a template, and start new tasks from it (see
  [Templates](#templates)).
- **Custom statuses**: rename, recolour and reorder them, or add your own. Each one counts as *To do*,
  *In progress*, *Waiting*, *Done* or *Cancelled* for progress and statistics.
- **Subtasks** have their own progress. Add several at once by separating them with `;`.
- **Attachments**: attach photos and files to a task (see [Attachments](#attachments)).
- **Repeats** can be:
  - daily
  - weekly, on the days you choose
  - every weekday
  - monthly, including the last day of the month
  - yearly
  - every N days, weeks, months or years
  - "repeat from when it's done"

  Finishing a late repeating task doesn't leave a trail of overdue copies.
- **Reminders**:
  - at the due time, or 10 min, 30 min, 1 h or 1 day before, or at any date and time
  - **several for one task**, for example 1 day, 1 hour and 10 minutes before
  - **like an alarm**: full screen, with sound until you answer, also over the lock screen
  - **repeat until done**: again every 5, 10, 15, 30, 60 or 120 minutes until you tick it off or say *Stop*
  - notification buttons: *Mark done*, *In 1 hour* and *Tomorrow*
  - an optional morning summary
- **Time tracking**:
  - start and stop a timer, which shows an ongoing notification with a running clock
  - add or remove time by hand
  - compare the time spent with the estimate
  - a **focus timer** with work sessions and breaks (see [Focus timer](#focus-timer))
- **Also**:
  - an activity log for each task
  - duplicate a task, or share it as text
  - a trash you can restore from, emptied after 7, 30 or 90 days, or never

### Statistics
Statistics cover the last 7, 30 or 90 days, or all time:
- completion rate, on-time rate, and today, this week and subtask rates
- tasks completed per day, tasks created vs completed per week, and a heatmap of finished tasks per day
- tasks by status (a donut chart), and by project, priority and tag with their rates. Tap one to see its tasks.
- current and best streak, average time to finish, and your most productive weekday and hour
- time tracked per project, and how accurate your estimates are

### Look
- The 59 backgrounds of Budget Tracker: classic, light and pastel, dark, papers and high contrast. Each one comes with
  its matching accent.
- 52 accent colours.
- 11 fonts, including Carlito (compatible with Calibri), Inter, Poppins and Lato.
- Five text sizes, on top of the system size.
- Compact lists.
- Fast with thousands of tasks: long lists load as you scroll, and coming back to the app doesn't redraw what hasn't
  changed.

### System
- **Home-screen widget**: today's progress and the tasks due today or overdue. Tick them off, or open them, from the
  widget.
- **Add from any app**: Share, the menu on selected text, and a Quick Settings button (see
  [Add from any app](#add-from-any-app)).
- **App shortcuts**: Add task, Thought, Notes, Board and Stats.
- **Backup & restore**: see below.
- **Notes widget**: a checklist or note on the home screen, with items to tick off there.
- **Print, PDF and CSV** (see [Print, PDF and spreadsheets](#print-pdf-and-spreadsheets)).
- **Calendar export**: open tasks with a due date as an `.ics` file (see [Calendar export](#calendar-export)).
- **App lock** with a PIN, fingerprint or face, and **Hide in Recent apps** (see [App lock](#app-lock)).
- **Problem reports**: crashes and freezes are kept on the phone for you to read or share (see
  [Problem reports](#problem-reports)).

## Notes and checklists

![The Notes page, editing an item, and a plain note](docs/notes.png)

The **Notes** page is for small things that need no date or status: *buy a pen from Amazon*, *take a xerox*.
- **Quick list**: write something in the field and press *Done* on the keyboard or **+**. The field is ready for the next
  one at once. Paste several lines to add them all.
- **Tick** what's done. It moves to the bottom, where *Clear* removes everything ticked. *Untick everything* (⋮) starts a
  list again, for packing or the monthly shopping.
- **Tap an item** to change it, move it to the top or to another list, open its link, or delete it.
- **Make it a task** opens quick add with the item, to give it a date, reminder or priority. It leaves the list once the
  task is added.
- **+** makes another checklist, or a **plain note** with a title and free text, which saves itself. Hold **+** to go
  straight to a new note. A note can be turned into a checklist, and back.
- **Prices** for a shopping list: a price and quantity for each item, with the total and what's left. The currency can be
  chosen in Settings.
- **Reminders** on a note, or on one item of a list.
- **Photos, drawings and files** in a note.
- **Colours and folders** keep many notes apart.
- **Pin** what you need most on top, and **share** a list or note as text. A search field appears from 6 notes on.
- **Save to Notes** is in other apps' *Share*, and in the menu on selected text. A line or two (a product and its link)
  goes on the checklist on top, a list with bullets becomes a checklist of its own, and anything longer a note. It's
  also the way to bring notes over from another notes app.

Deleting, clearing and moving can be undone from the snackbar. Deleted notes go to the **trash**, next to deleted tasks,
and can be brought back from there. What you've typed but not added yet is kept when you leave the app. Notes are part of
every backup.

## Thoughts and drawings

![Thoughts by day, the field on Today, all drawings, and one being drawn](docs/thoughts.png)

The switch at the top of the **Notes** page leads to both. So do the squares on **Today**.

**Thoughts** are for whatever crosses your mind during the day. Write a line, tap *Save*, and it's kept with its time.
- **Where you are**: on **Today** (this can be turned off), on the Notes page, or over any other app with the Quick
  Settings button *Write a thought* or the app icon's *Thought* shortcut. An unfinished one is still there when you come back.
- **Found again**: by day, by a star, by words with # (each gets a button), and by search. *Looking back* shows one from
  this day a week, a month or years ago.
- **What becomes of it**: a task (the first line; the others are its notes), items on a checklist, or a note. It can also
  remind you, or be shared. Making a task or an item copies it; the thought stays.
- The **weekly review** lists the week's thoughts, and all of them can be exported as a PDF or CSV.

**Drawings** are sheets of paper to draw or write on, with a finger or a stylus. They save themselves, and you can go on
with one later: it's kept as lines, not only as a picture, so even old lines can be undone.
- **Tools**: pen, highlighter, eraser, straight lines, rectangles and ellipses, three widths, and any colour.
- **Paper**: plain, lined, squared or dotted. It can be changed under a finished drawing, and the eraser leaves it alone.
- **Two fingers** make the sheet up to 8 times bigger and move it.
- **Stylus**: pressing harder draws wider, and the pen's button or other end erases. Once a pen is used, only the pen
  draws, so your hand can rest on the screen. The button with the hand lets fingers draw again.
- **In order**: names, a pin for the top, copies, sharing as a picture, and the trash. On a tablet held sideways, new
  sheets are wide.

Both are in every backup, except that the readable JSON file has no attached files, so no drawings.

## Habits and goals

![Habits, a goal and the weekly review](docs/habits.png)

The button with the squares on **Today** opens both; they are also under **Settings → Organise**.
- **Habits**: every day or on the days you choose, once or several times a day (8 glasses of water). Each shows its last
  week, how many days in a row, the best run, and a heatmap of the past months. It can remind you at its time. Today's habits are on
  the **Today** page too.
- **Goals**: something bigger, with a date if you like. Link tasks to it, from the goal or in the editor, and it shows how
  far along it is.

## Calendar views

![The week, the day by the hour and the timeline](docs/calendar.png)

- **Week**: the days under each other, or side by side on a tablet. Hold a task and drag it to another day.
- **Day**: an hourly planner. Drag tasks without a time (and late ones) into the hours, drag them to another time, or tap
  an hour to add a task there. A block is as long as the task's estimate.
- **Timeline**: a bar for each task from its start to its due date, in its project's colour, with arrows between tasks that wait for
  each other. Hold a bar and drag it to move the task. Three zoom steps.
- **The phone's calendar**: the calendar button at the top shows its events next to your tasks. Android asks for permission
  then. Events are only read: never changed, saved or put in a backup.

## Smart features

![Suggestions from past tasks, automatic rules, own fields and search](docs/smart.png)

All of this is worked out on the phone.

### Suggestions
When a new task looks like earlier ones, quick add offers what those had: *As before: Monday · High · #home*. One tap
fills in the day (the same day of the month, the same weekday, or as long as it usually takes), time, priority, project, tags
and estimate. **Settings → Suggest from past tasks** turns it off.

### Automatic rules
**Settings → Automatic rules**: *when a task has the tag #urgent, set the priority to High.*

| When a task… | Then… |
|---|---|
| has a tag | set the priority |
| is in a project | add a tag |
| has a priority, or a higher one | put it in a project |
| has some words in its title | set a due date |
| gets a status | pin it, remind me, ring like an alarm, or set the status |

A rule runs once, when a task starts to match it, so what you change by hand afterwards stays. It never lowers a priority or
replaces a due date or reminder you set.

### Own fields
**Add a field** in the editor, or **Settings → Own fields**: money, a number, a phone number (with a button to call it), a
link (with a button to open it), or text. Every task then has it. Costs show in the task lists, and all fields are in the
spreadsheet.

### Weekly review
What you finished, compared with the week before, your best day, what slipped (with *Move to today*), habits, goals, time
tracked, the week's thoughts and the week ahead. Today offers it when a week ends; earlier weeks are one tap back.

### Search everything
The magnifier on **Today** searches tasks (finished ones too), notes and lists, thoughts, names of drawings and attached
files, goals and habits at once.

## Print, PDF and spreadsheets

![A task list and a weekly review on paper, and the export screen](docs/print.png)

The printer button is on **Tasks** (what's shown now), in a selection, in a note and in the weekly review. **Backup &
restore** and the squares on **Today** open it for everything.
- **PDF**: a task list by project with boxes to tick, notes and subtasks; a checklist with its prices; habits, goals, thoughts or
  the weekly review. The first page is shown before you **save**, **share** or **print** it.
- **CSV** for Excel, Sheets or LibreOffice: tasks (with goal and own fields), notes and lists, habits (a row for each day), goals
  and thoughts. It's formula-safe: text starting with `=`, `+`, `-` or `@` is never run as a formula.

## Advanced features

![Swiping a task, quick add, Plan my day and saved views](docs/quick.png)

### Add from any app
Quick add opens over the app you're in, and you're back there once the task is added:
- **Share → Add to tasks** makes a task from a link, a text, photos or files. A web page's title becomes the task and
  its link goes to the notes. Files are attached (up to 20 at once, 25 MB each).
- **Select text → Add to tasks**, in the menu with Copy and Paste.
- **A Quick Settings button**, *Add task* (and one for thoughts, *Write a thought*). **Settings → Quick access** adds them,
  and the home-screen widget.
- The widget's **+** and the app icon's *Add task* shortcut.

With the app lock on, it asks for the PIN first.

### Plan my day
The card on **Today** goes through your overdue tasks, then up to 15 open tasks without a date, one at a time. Tap
*Today*, *Tomorrow*, *This weekend*, *Next week*, another date, *Done* or *Skip*. *Back* takes the last answer back,
and at the end you can undo everything. Once you've gone through the list, the card stays away until tomorrow or until
something is overdue.

### Saved views
On **Tasks**, set the filters, sort order, grouping and search text you use often, then tap **Save view**. The view
appears as a chip at the top, one tap away. Long-press it to rename it, update it to what's shown now, move it to the
front, or delete it. Views are part of backups.

![The focus timer, and the app lock](docs/focus-lock.png)

### Search operators
Type them in the search box of **Tasks**, alone or with plain words. The help button next to the box lists them.

| Operator | Finds |
|---|---|
| `#work`, `tag:work` | tasks with that tag |
| `+home`, `project:home` | tasks in that project |
| `!urgent`, `!high`, `!medium`, `!low`, `!none` | that priority |
| `status:waiting` | tasks with that status |
| `due:today`, `tomorrow`, `yesterday`, `overdue`, `week`, `month`, `none`, `any`, `2027-01-15` | by due date |
| `before:2027-01-01`, `after:today`, `before:+7` | due before or after a date, or a number of days from today |
| `is:open`, `active`, `waiting`, `done`, `cancelled`, `pinned`, `repeating`, `overdue`, `late`, `blocked`, `timer` | by state |
| `has:subtasks`, `attachments`, `notes`, `reminder`, `due`, `estimate`, `time`, `dependencies` | tasks that have it |
| `-word`, `-#tag`, `-is:done` | anything, turned around |
| `"two words"` | words together |

Searching for finished tasks (`is:done`, `is:cancelled`, `is:late`, or a closed status) shows them even when
*Show finished* is off.

### Dependencies
In the editor, **Waiting on** picks the tasks this one waits for. Until each of them is done or cancelled, the task
shows a lock and *Blocked*, and `is:blocked` finds it. The task those tasks wait on lists how many are waiting on
it. A task can't wait on itself, or on a task that already waits on it (directly or further down the chain). Deleting
a task for good removes it from every list.

### Priority matrix
The first chip on the **Board**, *⊞ Priority matrix*, sorts the open tasks into four boxes:

| | Due by tomorrow | Not due yet |
|---|---|---|
| **High or urgent priority** | **Do first** | **Plan** |
| **Lower priority** | **Quick wins** | **Later** |

The app remembers the choice. The project filter still applies.

![The priority matrix on a tablet](docs/tablet-matrix.png)

### Templates
**Templates** (the bookmark button in the editor) saves the task as a template. It keeps the title, notes, priority,
project, tags, repeat, estimate, subtasks, the due date as a number of days from today, the time and the reminder.
Choose a template in a new task to fill everything in at once. **Settings → Organise → Templates** lists them; tap one
to delete it. Templates are part of backups.

### Focus timer
Tap **Focus** in a task's *Time tracking* to open the focus timer:
- A **focus session** (25 minutes) runs the task's own timer, so the time counts as tracked time and shows in its
  statistics. Starting moves a *To do* task to *In progress*, like the task's timer.
- A **short break** (5 minutes) follows each session, and a **long break** (15 minutes) follows every 4 sessions.
  Each length can be changed on the timer's screen.
- When a break ends, the next session waits until you tap *Start*.
- **Pause**, **Break now** (end the session early), **Skip break** and **Stop**. A countdown notification has the
  same buttons and stays while the timer runs.
- An alarm ends each session or break on time, even with the app closed. If the phone delays the alarm, the session
  still ends at the right minute, and its time is tracked only up to then.
- The timer survives a restart of the phone. While it runs, a timer button on the main screen opens it, and the
  screen stays on while you watch it.

### Calendar export
**Backup & restore → Export to calendar** saves the open tasks that have a due date as an `.ics` file. Google
Calendar, Outlook, Apple Calendar and other calendar apps can import it:
- one event per task: all day, or at its time, lasting as long as its estimate (else half an hour)
- the status, project, subtask progress and notes in the description, tags as categories, and the priority
- the task's reminder as the event's alarm
- each event keeps the same ID, so importing a newer file updates the events instead of adding copies

### App lock
**Settings → Privacy → App lock** asks for a PIN of 4 to 8 digits whenever you come back to the app:
- **Unlock with fingerprint or face** (or the phone's own screen lock) when the phone has one.
- **Lock again after**: at once, or after 1, 5 or 15 minutes, or an hour away. Opening the camera or a file picker
  from the app doesn't count as leaving it.
- After 5 wrong PINs, it makes you wait 30 seconds before trying again.
- The PIN is stored only as a salted PBKDF2-HMAC-SHA256 hash (120,000 rounds). Database backups carry it so a
  restore keeps the lock, but the readable JSON backup never does.
- **Hide in Recent apps** blanks the app in the app switcher and blocks screenshots.

### Problem reports
If the app crashes, freezes (ANR) or is stopped by Android because of a problem, a short report is saved on the phone.
It has the time, the app and Android version, the device model, and the error, with no task data. Nothing is sent
anywhere. The next time you open the app it offers to show the report, and **Settings → About → Problem reports**
lists the latest 20. You can share or copy any of them, or delete them all.

## Attachments

![A task's attachments, and a photo in the viewer](docs/attachments.png)

In the task editor, **Attachments → Attach** offers three ways to add something:
- **Take a photo** with the camera app
- **Photos from the gallery**, through Android's photo picker (several at once)
- **Any file**: a PDF, a document, a recording or anything else, through the system file picker (several at once)

Photos show as thumbnails. Tap one to see it full screen, then open it in another app, share it, or remove it.
Tap any other file to open it in an app that can show it. Long-press any attachment for the same choices. The task
list shows a paperclip with the number of attachments.

- **Copies are kept in the app.** An attachment stays even if the original is moved or deleted, and it is part of
  full backups.
- **Photos are made smaller**: at most 2048 pixels on the long side, turned the way the camera was held, and saved as
  JPEG (PNG for pictures with transparency). That is about 0.5 MB a photo, still sharp on any screen. Other files are
  kept exactly as they are, up to 25 MB each.
- On a saved task, an attachment is kept as soon as it's added. On a new task it is kept when you save the task, and
  deleted if you discard it.
- Duplicating a task copies its attachments. Deleting a task for good, from the trash, deletes them.
- The app needs **no camera or storage permission**. The camera app saves the photo into a place the app gives it,
  and pickers hand over only the files you choose. Other apps get read-only access to a single attachment, only when
  you open or share it.

## Backup and restore

![Backup & restore and Restore backup](docs/backup.png)

**Settings → Backup & restore** works like the backups of Budget Tracker. Everything is a file, on the phone or in a
folder you choose. The app has no internet access, so it never uploads anything.

| Backup | File | Has | Password |
|---|---|---|---|
| **Back up now** | `tasks-backup-2026-12-03.zip` | the whole database (tasks, notes, thoughts, drawings, habits, goals, rules, statuses, projects, tags, activity, trash), every setting and every attached file | yes, when a backup password is set (`.zip.enc`) |
| **Readable backup** | `tasks-backup-2026-12-03.json` | the same data and settings, as plain text you can read or process; it lists attachments but doesn't hold the files, so it has no drawings either | never; it leaves out the backup password |
| **Automatic backup** | `tasks-backup-2026-12-03_143005.zip` | the same as *Back up now* | yes, when set (`.zip.enc`) |
| **Export as spreadsheet** or **PDF** | `Tasks-2026-12-03.csv`, `.pdf` | tasks, notes, thoughts, habits or goals (see [above](#print-pdf-and-spreadsheets)) | no; this is an export, not a backup |
| **Export to calendar** | `tasks-2026-12-03.ics` | the open tasks with a due date, as calendar events | no; this is an export, not a backup |

What is inside these files, and how to open them on a computer, is in [Data and backup files](docs/data-and-backups.md).

### Automatic backups
- Choose a **backup folder** with the system folder picker. It can be on the phone, on an SD card, or in a folder
  that your file app keeps somewhere else.
- **How often**: daily, weekly or monthly. The backup runs when it's due: an inexact alarm (so the phone isn't woken
  for it), when the app starts, and after a restart of the phone.
- **Back up every time you leave the app**: a backup in the background whenever something changed since the last one.
  Opening the file picker from the app doesn't count as leaving it.
- Automatic backups run as a system job, so Android lets one with many photos finish after you left the app.
- **Backups to keep**: each backup is a new file, named with its date and time. The folder keeps the latest 3 (or
  1, 2, 5, 10, 20 or 30) and deletes older automatic backups. Files you saved there yourself are never deleted.
- **A new installation never pushes your backups out.** While the app has no tasks, it won't write a backup into a
  folder that already has backups, which could otherwise push your real backups out of the folder.
- If a backup fails, the screen says why. A scheduled backup that fails also shows a notification, then tries again
  6 hours later. A failure can happen if the folder was deleted, the SD card was removed, the folder's permission was
  taken back, or the storage is full. A half-written file is deleted, at the latest when the app starts again. A restore
  would refuse it anyway.

### Password-protected backups
Set a **backup password** (at least 6 characters). From then on, backups made by hand and automatic backups are
encrypted with AES-256-GCM. The key comes from the password via PBKDF2-HMAC-SHA256, with 600,000 rounds and a random
salt for each file. A wrong password, or a file that was changed or damaged, is detected rather than restored as
garbage. The password can't be recovered, so keep it somewhere safe.

Password-protected backups made by version 2.2.1 or newer need 2.2.1 or newer to restore. Older ones still restore.

### Restore
**Restore backup**:
- lists the backups in the backup folder, the latest first, with their date, time and size. Password-protected
  backups show a lock.
- restores a backup when you tap it.
- lets you pick any other `.zip`, `.db`, `.json` or `.enc` backup file from anywhere on the phone. Backups made
  before version 1.2 (`.db`, without attachments) still restore.

A restore replaces every task, status, project, tag and setting with the backup's. Before anything is replaced, the
whole file is unpacked and checked: it must be a Task Tracker backup, complete, undamaged, and not made by a newer version
of the app. It can be cancelled until then. If the check fails or the storage is too full, nothing changes. Afterwards, the
app:
- reschedules reminders, the morning summary, timers, the widget and automatic backups to match the backup
- cancels the reminders of the tasks that were replaced
- asks for notification permission if the restored tasks need it

**Moving to a new phone.** Install the app, then tap **Restore a backup** on the welcome screen and choose the folder
with your backups. The latest backup is offered at once. Android gives each installation its own access to folders,
so a backup folder saved in a backup is kept only where the app can still use it. Otherwise the folder you restored
from becomes the backup folder.

## Limits

| What | Limit |
|---|---|
| Attached file | 25 MB each; photos are made smaller, to 2048 pixels |
| Files shared to a new task at once | 20 |
| Text of a note | 300,000 characters |
| Full backup | any size; to restore it, the phone needs about as much free storage (see [Size limits](docs/data-and-backups.md#size-limits)) |
| Readable backup (JSON) | 64 MB of text |
| Automatic backups kept | the latest 1 to 30 |
| Backup password | at least 6 characters; it can't be recovered |
| PIN of the app lock | 4 to 8 digits |
| Tasks on the widget | 40 |
| Zoom in a drawing | 8 times |

- The app is in English only, and needs Android 16 or later.
- There is no sync: the app never goes online. To move to another phone, use a backup.
- A drawing made inside a note or a task is a picture, and can't be changed later. One under **Notes → Drawings** can.

## Every screen size

The layout is built in code and adapts to the window, not to the type of device. It works on small and large phones,
foldables (folded and unfolded), tablets, in landscape, in split screen, and in free-form and desktop windows:

- Below 600 dp wide, navigation is at the bottom. From 600 dp, it's a navigation rail.
- Pages flow into 1 to 3 columns as the width allows, and text columns keep a readable width.
- The board's columns, the calendar's cells (dots, or titles when there's room) and the charts size themselves to the
  window.
- Rotating, folding or resizing keeps the current tab, filters, scroll position, selection and any unsaved edits.

| Tablet (landscape) | Foldable (unfolded) |
|---|---|
| ![Tablet](docs/tablet-today.png) | ![Foldable](docs/foldable-stats.png) |

![Board on a tablet](docs/tablet-board.png)

![Editor, settings, appearance, two more themes](docs/phone-more.png)

## Android 16 and 17

- `minSdk 36` (Android 16), and `targetSdk 37` / `compileSdk 37` (Android 17).
- Edge-to-edge on every screen, with insets handled and transparent system bars.
- Predictive back (`OnBackInvokedCallback`). Back clears a selection or a search first, and the editor asks before
  dropping unsaved changes.
- No orientation locks or size restrictions, following the large-screen resizability rules of Android 16 and later.
- Exact reminders when *Alarms & reminders* is allowed. Otherwise, reminders come within a few minutes of the time.
  Only the next 100 reminders hold an alarm (Android allows an app 500), and the others follow as those ring.
- The app asks for notification permission only when a reminder or the morning summary needs it.
- Backups use the Storage Access Framework (the system file and folder pickers), so the app needs no storage
  permission.

## Privacy and permissions

| Permission | Why |
|---|---|
| `POST_NOTIFICATIONS` | reminders, the morning summary, running timers, the focus timer, a failed automatic backup |
| `SCHEDULE_EXACT_ALARM` | reminders and focus sessions at the exact minute (optional; you can turn it off in system settings) |
| `RECEIVE_BOOT_COMPLETED` | to set reminders, the focus timer and the backup schedule again after a restart |
| `VIBRATE` | haptic feedback |
| `USE_FULL_SCREEN_INTENT` | reminders that ring like an alarm, over the lock screen (only for tasks you choose it for) |
| `READ_CALENDAR` | showing the phone's calendar events next to your tasks (optional: asked only when you switch that on) |
| `USE_BIOMETRIC` | unlocking the app lock with a fingerprint or face (granted at install; nothing is asked) |

Attachments need no permission: see [Attachments](#attachments).

The notification buttons and alarms go to a receiver that other apps can't reach. The only parts open to other apps are
the main screen, quick add and *Save to Notes* (for Share and selected text), and the parts Android itself uses: the two Quick Settings buttons,
the two widgets, and the receiver for a restart, an app update or a clock change. Quick add takes only files another app
shares with it, never a file path or one of the app's own files.

The app doesn't request `INTERNET`, so it can't send anything anywhere. Android's own cloud backup is turned off
(`allowBackup="false"`). Your data leaves the phone only as files you choose to make.

## Install

The app needs **Android 16 or later**. It isn't in an app store, and this repository holds only the source code: build the
APK yourself (see [Building](#building)), or get `TaskTracker.apk` from someone who did and whom you trust.

1. Copy `TaskTracker.apk` to the phone and tap it.
2. If Android asks, allow your browser or file app to install apps.
3. Tap **Install**.

From a computer: `adb install TaskTracker.apk`, or `adb install -r TaskTracker.apk` for an update.

- **Update**: install the new version over the old one. Your data stays. Don't remove the app first: that deletes its data.
- **"App not installed"**: the new APK is signed with another key (someone else's build), or is older than what you have.
  Make a full backup, remove the app, install the new one, and restore. Backups work with any build that isn't older.
- **Remove the app**: make a backup outside the app first, because Android deletes its data with it.

## Building

**Android Studio**: open the folder and run the `app` configuration. It uses the Android Gradle plugin 9.3.0 and
Gradle 9.5.0 (the first plugin release that supports API 37).

**Without Android Studio or the SDK** (on Linux, with Java 17 or later):

```sh
scripts/build-apks.sh            # → build/manual/TaskTracker.apk, TaskTracker.apks, app.aab
scripts/build-apks.sh --check    # only compile
```

The script downloads Google's bundletool once, and checks its checksum. Bundletool ships `aapt2`, the d8 dexer and the
Android framework jars. The script signs with `~/.task-tracker/release.jks`, which it creates on first use; set
`KEYSTORE_PASS` for later builds.

## Tests

```sh
scripts/test.sh                                         # all tests
scripts/test.sh RepoTest                                # one class
SCREENSHOTS=build/screenshots scripts/test.sh ScreensTest   # also saves screenshots
```

In Android Studio, run `./gradlew test` instead. There are 383 tests. The script runs them in parallel, one part per
processor core (`JOBS=1` runs them one after the other).

**Plain JUnit tests**
- `QuickParseTest`, `RecurrenceTest`, `StatsTest`, `TaskQueryTest`: the quick-add parser, repeat rules, statistics,
  and filters and sorting.
- `SearchTest`: words and phrases, tags, projects, statuses, priority, dates, `is:` and `has:`, and text that only
  looks like an operator.
- `CryptoTest`: password-protected backups. It covers the round trip, Unicode passwords, a salt and IV for each file,
  content of any size, files from before version 2.2.1, and that wrong passwords, every changed byte, files cut short,
  pieces moved or left out and absurd round counts are all refused.

**Robolectric tests**
- `RepoTest`: the database, undo, repeating tasks, timers and reminders.
- `BackupTest`, `CsvTest`: the JSON backup, and the tables for spreadsheets.
- `NoteAlarmsTest`: reminders of notes, items and habits, also of those that came while the phone was off.
- `HabitsGoalsTest`, `HabitsGoalsScreenTest`: streaks, best runs, days off, goals and their progress, and their screens.
- `SlotsTest`, `CalendarViewsTest`: blocks next to each other in the day, dragging tasks to an hour or another day, the
  timeline's arrows, and the phone's calendar with a made-up calendar.
- `SmartTest`, `SmartScreensTest`: suggestions, rules, own fields, the weekly review and the search over everything.
- `GuideTest`: every topic of *How to use* is complete, its examples and word lists do what it says, and its buttons lead
  to the right place.
- `GuideDocTest`: [docs/guide.md](docs/guide.md) says the same as the guide in the app, and writes it again when asked to.
- `DocsTest`: the example files in [Data and backup files](docs/data-and-backups.md) are ones the app reads.
- `ExportTest`: the printed pages, drawn on pictures (nothing outside the margins, long texts over several pages), and
  saving and sharing. The PDF file itself is made by Android, which the tests can't run.
- `AlarmScreenTest`: the alarm-style reminder.
- `DbBackupTest`: database backups bring back every task and setting, and the backup password only from a database
  backup. It also checks:
  - a backup is one consistent moment, and doesn't write to the app's own database
  - other apps' databases, damaged files, files cut short and backups from a newer version are refused, with nothing
    changed
  - damaged settings are skipped
- `AutoBackupTest`: automatic backups. It covers:
  - file names, and the folder's backups listed latest first
  - the folder keeping the latest backups, never deleting files saved by hand
  - what counts as a change
  - the schedule, and the wait after a failure
  - encrypted automatic backups
  - a new installation never pushing backups out
  - half-written files deleted, also after the app was stopped
  - backup folders from another phone forgotten
  - opening the file picker not counting as leaving the app
  - the backup made on leaving the app, and that it runs as a job
- `RestoreTest`: the Restore screen with its real dialogs. It covers:
  - a new phone offered the latest backup, with everything back
  - a password-protected backup (wrong password, then the right one)
  - a readable backup
  - a file that isn't a backup, or is damaged
  - cancelling while a backup is read, and turning the phone
  - reminders of replaced tasks cancelled
- `AttachmentsTest`: attached files. It covers:
  - big photos made smaller, other files kept as they are, files over 25 MB refused
  - attachments copied with a duplicated task, and deleted with a task deleted for good or with everything
  - full `.zip` backups (with and without a password) bringing back every file, also when they are over 200 MB
  - incomplete and changed backups, a wrong password and a full phone: nothing changes, and nothing is left behind
  - a backup from before attachments still restoring
  - a backup that tries to write outside the attachments folder, or has no database, refused
  - files no attachment uses cleaned up
- `AttachmentEditorTest`: attaching in the task editor with the real dialogs. It covers a file from the picker, a
  photo from the camera app (with the screen turned while the camera is open), the attachments of a new task kept on
  Save and deleted on Discard, the photo viewer and removing, and that other apps can only read attachments.
- `QuickAddTest`: the quick-add buttons and suggestions, adding several in a row, pasted lists, turning the phone, and
  what other apps share (pages, selected text, long texts, files), also with the app lock on.
- `SwipeTest`: swiping with real touches, without getting in the way of scrolling and tapping.
- `PlannerTest`, `ViewsTest`: Plan my day with its steps back and undo, the daily tip, and saved views.
- `NotesTest`: checklists and notes. It covers colours, folders, prices, the trash, ticking, moving and undo, turning one kind into the other, what other apps
  share, both kinds of backup, and updating a database from before notes.
- `NotesPageTest`: typing one item after the other, what's typed surviving a rotation and a restart, an item becoming a
  task, links, search, the note editor and *Save to Notes*.
- `ThoughtsTest`: writing thoughts down in every place, the draft that waits, stars, #words, search, looking back, and what
  one can become.
- `DrawingsTest`: drawing with simulated fingers, a pen with pressure and a resting hand, zooming, every tool, saving
  itself and going on later, and the drawings on the Notes page.
- `LongListsTest`: 3,000 tasks. Only the rows near the screen are built, and nothing is redrawn without a change.
- `RemindersTest`: only the next 100 reminders hold an alarm, and the others follow; several for one task, and repeating
  until done.
- `DependenciesTest`: blocked until finished or cancelled, never in a circle, copied with a task and kept in
  backups, and a backup from before dependencies still restoring.
- `TemplatesTest`: saving and using templates, and templates in backups.
- `BoardMatrixTest`: the four boxes of the priority matrix, and the matrix on a tablet.
- `FocusTest`: sessions as tracked time, breaks and long breaks, pause and resume, a late alarm still ending a session
  on time, stopping, another task taking over, and a deleted task ending it.
- `IcsTest`: the calendar file. It covers all-day and timed events in UTC, escaping, priority and alarms, only open
  tasks with a date, and long lines folded without splitting a character.
- `LockTest`: the PIN kept only as a slow hash, choosing a PIN (asked twice), unlocking, the wait after wrong PINs,
  locking again after the chosen time away, turning the lock off (needs the PIN), and Hide in Recent apps.
- `ProblemReportsTest`: a crash written down and offered once, only the latest 20 kept, and a freeze (ANR) trace cut
  to what matters.
- `ManifestTest`: exactly the permissions listed above (no internet, camera or storage), and which parts are open to
  other apps.
- `MonkeyTest` (from Budget Tracker): opens every screen, with sample data and empty, turns it, then taps every
  button and every dialog it opens. It fails on any crash, on a control too low for a finger (under 32 dp), and on a
  screen whose controls it can't find. Set
  `MONKEY_ONLY=Settings,Focus:running` to run only some screens.
- `ScreensTest`: every screen on six window sizes, in all 59 themes and every font and text size. It also covers the
  editor's unsaved-changes flow, quick add, selection, and the Backup and Restore screens on a phone and a tablet.

Robolectric runs the tests on Android 16 (SDK 36), the newest version it supports. `scripts/test.sh` fetches JUnit
and Robolectric from Maven Central. Robolectric calls a few `androidx.test` classes that are only on Google's Maven,
so `scripts/test-stubs` stands in for them.

## Project layout

```
app/src/main/java/io/github/tanay7/tasks/
  data/    Model, Db (SQLite), Repo (all reads and writes, undo), QuickParse, Recurrence, Stats,
           TaskQuery (filter/sort/group), Prefs (settings, and those a backup carries),
           Backup (JSON), Csv (spreadsheets), DbBackup (full .zip and database backups), Crypto (AES-256-GCM, PBKDF2),
           Attachments (copying, shrinking photos, thumbnails, cleanup), Search (search operators),
           Notes (checklists, notes, thoughts, drawings), Sketch (a drawing's lines), Habits, Goals, Fields (own fields), Rules, Suggest, Review,
           Slots (the day planner's columns), Templates, Views (saved views), Ics (calendar export)
  ui/      MainActivity + Today/Tasks/Notes/Board/Calendar/Stats pages, TaskActivity (editor),
           Thoughts and Drawings (parts of the Notes page), NoteActivity (plain notes), DrawActivity, HabitsActivity, GoalsActivity, ReviewActivity,
           SearchActivity, ExportActivity with Report, Paper and Pdf, AlarmActivity,
           GuideActivity and Guide ("How to use"; its text is res/raw/guide.txt),
           WeekPlan, DayPlan and TimelinePlan (calendar views), SaveNoteActivity ("Save to Notes" in other apps), Links,
           Settings, Appearance, Manage (statuses, projects, tags, rules, fields, trash), BackupActivity,
           RestoreActivity, FocusActivity, LockActivity, Problems, QuickAdd,
           AddActivity (quick add from other apps), Planner (Plan my day), Tips, SwipeRow, Lazy (long lists),
           Batch, Pickers, charts (Ring, Bar, Donut, Heatmap),
           Kit/Ui helpers, themes (Appearance, Typo)
  system/  TasksApp, Reminders (alarms, notifications, timers), AlarmReceiver (the app's own alarms and buttons),
           SystemReceiver (restart and clock changes), AutoBackup and BackupJob, Focus (the focus timer), Lock
           (PIN and when to lock), ProblemReports (crashes and ANRs), AttachmentProvider (files for other apps and the
           camera), TaskWidget, NotesWidget, NoteAlarms, PhoneCalendar, WidgetAction, AddTile and
           ThoughtTile (the Quick Settings buttons)
app/src/test/  unit and Robolectric tests (TestFolder: a backup folder in memory)
scripts/       build-apks.sh, test.sh
docs/          the guide, data and backup files, notes for developers, and pictures
```

The app uses plain Java and the Android framework only: no AndroidX and no third-party libraries. The APK is about
2.4 MB, most of it fonts.

The fonts Carlito, Inter, Poppins and Lato are under the SIL Open Font License (see `app/src/main/assets/fonts`).
