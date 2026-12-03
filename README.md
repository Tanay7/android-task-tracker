# Task Tracker

A feature-rich, fully offline task tracker for Android 16 and Android 17. Custom statuses on a
board, completion rates and statistics, reminders, repeating tasks, subtasks, time tracking and
the 59 background themes of Budget Tracker. No account, no internet permission, no tracking:
your tasks never leave the device unless you export them.

![Today, Tasks, Board, Calendar and Stats on a phone](docs/phone.png)

## Features

**Planning**
- **Today**: greeting with today's completion ring, due / overdue / done-today / streak counts,
  overdue tasks with *Move to today*, due today, pinned and in-progress work, the next 7 days,
  and running timers with live clocks.
- **Tasks**: search, filters (status, project, tag, priority, due date), seven sort orders,
  grouping by status, project, due date or priority, and a completion bar for what is shown.
- **Board**: one column per status; drag cards between columns (or use the ⋯ menu), filter by
  project, add straight into a column.
- **Calendar**: month view with dots (or task titles on wide screens), the chosen day's tasks and
  progress, add to any day.
- **Quick add** understands plain text: `Call mum tomorrow 6pm #family !high`,
  `Gym every mon and thu 7am +Health`, `Pay rent monthly`, `Report fri 5pm`, `in 2 weeks`,
  `dec 24`, `every 3 days`, `!1`–`!4`. A live preview shows what it picked up.
- **Select several tasks** (long press) to finish, move, re-date, re-prioritise, tag, pin or
  delete them at once. Every change can be undone from the snackbar.

**Tasks**
- Title, notes, status, priority (none → urgent), project, tags, due date and time, start date,
  estimate, pin.
- **Custom statuses**: rename, recolour, reorder, add your own; each counts as *To do*,
  *In progress*, *Waiting*, *Done* or *Cancelled* for progress and statistics.
- **Subtasks** with their own progress (add several at once with `;`).
- **Repeats**: daily, weekly on chosen days, every weekday, monthly (incl. the last day),
  yearly, every N days/weeks/months/years, and "repeat from when it's done". Finishing a late
  repeating task does not leave a trail of overdue copies.
- **Reminders** at the due time or 10 min / 30 min / 1 h / 1 day before, or at any date and time;
  notification buttons *Mark done*, *In 1 hour* and *Tomorrow*. Optional morning summary.
- **Time tracking**: start/stop a timer (an ongoing notification with a running clock), add or
  remove time by hand, compare with the estimate.
- Activity log per task, duplicate, share as text, trash with restore (emptied after 7, 30 or 90
  days, or never).

**Statistics** (7 days, 30 days, 90 days or all time)
- Completion rate, on-time rate, today / this week / subtask rates
- Completed per day, created vs completed per week, a heatmap of finished tasks per day
- By status (donut), by project, priority and tag, with rates — tap one to see its tasks
- Current and best streak, average time to finish, most productive weekday and hour
- Time tracked per project and estimate accuracy

**Look**
- The 59 backgrounds of Budget Tracker (classic, light and pastel, dark, papers, high
  contrast), each with its matching accent, 52 accent colours, 11 fonts (incl. Calibri-compatible
  Carlito, Inter, Poppins, Lato), five text sizes on top of the system size, compact lists.

**System**
- Home-screen widget: today's progress and the tasks due today or overdue; tick them off or open
  them from the widget.
- App shortcuts (Add task, Board, Stats).
- Backups: export everything as one JSON file and restore it, or export a CSV spreadsheet
  (formula-safe), through the system file picker.

## Every screen size

The layout is built in code and adapts to the window, not to the device type, so it works on
small phones, large phones, foldables (folded and unfolded), tablets, landscape, split screen,
free-form and desktop windows:

- below 600 dp: bottom navigation; from 600 dp: a navigation rail
- pages flow into 1–3 columns as the width allows; text columns keep a readable width
- the board's columns, the calendar's cells (dots → titles) and the charts size to the window
- rotation, folding and resizing keep the current tab, filters, scroll, selection and any
  unsaved edits

| Tablet (landscape) | Foldable (unfolded) |
|---|---|
| ![Tablet](docs/tablet-today.png) | ![Foldable](docs/foldable-stats.png) |

![Board on a tablet](docs/tablet-board.png)

![Editor, settings, appearance, two more themes](docs/phone-more.png)

## Android 16 and 17

- `minSdk 36` (Android 16), `targetSdk 37` / `compileSdk 37` (Android 17).
- Edge-to-edge throughout with insets handled on every screen; transparent system bars.
- Predictive back (`OnBackInvokedCallback`): Back clears a selection or search first, and the
  editor asks before dropping unsaved changes.
- No orientation locks or size restrictions (large-screen resizability rules of Android 16+).
- Exact reminders when *Alarms & reminders* is allowed; otherwise within a few minutes.
- Notification permission is asked for only when a reminder or the summary needs it.

## Building

**Android Studio**: open the folder and run the `app` configuration. Uses the Android Gradle
plugin 9.3.0 and Gradle 9.5.0 (the first plugin release that supports API 37).

**Without Android Studio or the SDK** (Linux, Java 17+):

```sh
scripts/build-apks.sh            # → build/manual/TaskTracker.apk, TaskTracker.apks, app.aab
scripts/build-apks.sh --check    # only compile
```

The script downloads (once, checksum-verified) Google's bundletool, which ships `aapt2`, the d8
dexer and the Android framework jars, and signs with `~/.task-tracker/release.jks` (created on
first use; set `KEYSTORE_PASS` afterwards). Install with `adb install build/manual/TaskTracker.apk`.

## Tests

```sh
scripts/test.sh                                         # all tests
scripts/test.sh RepoTest                                # one class
SCREENSHOTS=build/screenshots scripts/test.sh ScreensTest   # also saves screenshots
```

or `./gradlew test` in Android Studio. 60 tests: the quick-add parser, repeat rules, statistics
and filters (plain JUnit); the database, undo, repeating tasks, timers, reminders and backups
(Robolectric); and every screen on six window sizes, in all 59 themes and every font and text
size, the editor's unsaved-changes flow, quick add and selection (Robolectric). Robolectric runs
them on Android 16 (SDK 36), the newest it supports. `scripts/test.sh` fetches JUnit and
Robolectric from Maven Central; the few `androidx.test` classes Robolectric calls are stood in
for by `scripts/test-stubs` (that library is only on Google's Maven).

## Project layout

```
app/src/main/java/io/github/tanay7/tasks/
  data/    Model, Db (SQLite), Repo (all reads and writes, undo), QuickParse, Recurrence,
           Stats, TaskQuery (filter/sort/group), Prefs, Backup (JSON + CSV)
  ui/      MainActivity + Today/Tasks/Board/Calendar/Stats pages, TaskActivity (editor),
           Settings, Appearance, Manage (statuses, projects, tags, trash), QuickAdd, Batch,
           Pickers, charts (Ring, Bar, Donut, Heatmap), Kit/Ui helpers, themes (Appearance, Typo)
  system/  TasksApp, Reminders (alarms, notifications, timers), AlarmReceiver, TaskWidget,
           WidgetAction
app/src/test/  unit and Robolectric tests
scripts/       build-apks.sh, test.sh
```

Plain Java and the Android framework only (no AndroidX, no third-party libraries), so the APK is
about 2 MB, most of it fonts.

Fonts: Carlito, Inter, Poppins and Lato under the SIL Open Font License (see
`app/src/main/assets/fonts`).
