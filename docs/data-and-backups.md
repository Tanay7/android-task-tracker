# Data and backup files

What is in a backup, how to open one without the app, and what the values in it mean. For how to make and restore
backups, see [Back up your tasks](guide.md#backup) and [Restore, and move to a new phone](guide.md#restore).

- [Which file is what](#which-file-is-what)
- [Open a backup on a computer](#open-a-backup-on-a-computer)
- [Password-protected files](#password-protected-files)
- [The readable backup (JSON)](#the-readable-backup-json)
- [The tables](#the-tables)
- [Drawings](#drawings)
- [Size limits](#size-limits)

## Which file is what

| File | What it is | Can be restored |
|---|---|---|
| `tasks-backup-….zip` | full backup: the database, every setting and every attached file | yes |
| `tasks-backup-….zip.enc` | the same, with a password | yes |
| `tasks-backup-….json` | readable backup, without attached files and drawings | yes |
| `tasks-backup-….db`, `.db.enc` | full backup from version 1.1, without attached files | yes |
| `.csv`, `.pdf`, `.ics` | exports for other programs | no |

In the name, `2026-12-03` is a backup made by hand, and `2026-12-03_143005` (with the time) an automatic one. The app only
ever deletes automatic ones from the backup folder.

## Open a backup on a computer

A full backup is an ordinary zip file:

```
tasks.db                        the database (SQLite)
attachments/2153deff-….png      attached files, under names the app gave them
```

Open `tasks.db` with any SQLite program, such as [DB Browser for SQLite](https://sqlitebrowser.org), or from a terminal
with Python:

```python
import sqlite3
db = sqlite3.connect("tasks.db")
for row in db.execute("""
    SELECT t.title, s.name, date(t.due * 86400, 'unixepoch')
    FROM tasks t JOIN statuses s ON s.id = t.status_id
    WHERE t.deleted = 0 AND t.due >= 0 ORDER BY t.due"""):
    print(*row, sep=" | ")
```

The names the attached files had are in the table `attachments`: `file` is the name in the zip and `name` the original
one.

## Password-protected files

A `.enc` file is the backup, sealed with AES-256-GCM. A wrong password or a changed file is noticed, and nothing comes out.

| Bytes | What |
|---|---|
| 7 | `TTENC1` and a line feed |
| 4 | rounds of the key derivation, most significant byte first (600,000) |
| 16 | salt |
| 12 | IV |
| the rest | the encrypted file, then the 16-byte GCM tag |

The key is PBKDF2-HMAC-SHA256 of the password (UTF-8) with that salt and those rounds, 32 bytes long. The first 39 bytes
are authenticated too (as associated data).

You don't need the app to open one, only the password. With Python and `pip install cryptography`, save this as
`decrypt.py`:

```python
import getpass, hashlib, sys
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

data = open(sys.argv[1], "rb").read()
if data[:7] != b"TTENC1\n":
    sys.exit("Not a password-protected backup")
password = getpass.getpass("Backup password: ").encode()
key = hashlib.pbkdf2_hmac("sha256", password, data[11:27], int.from_bytes(data[7:11], "big"), 32)
plain = AESGCM(key).decrypt(data[27:39], data[39:], data[:39])
open(sys.argv[1].removesuffix(".enc"), "wb").write(plain)
```

`python3 decrypt.py tasks-backup-2026-12-03.zip.enc` writes `tasks-backup-2026-12-03.zip` next to it. That file is no
longer protected: delete it when you're done.

## The readable backup (JSON)

One object with everything in it:

```json
{
 "format": "task-tracker-backup",
 "version": 1,
 "db_version": 5,
 "exported": 1798255529600,
 "settings": { "theme": "i:3", "swipe": "b:true", "currency": "s:₹" },
 "statuses": [ { "id": 1, "name": "To do", "color": -10193781, "kind": 0, "position": 0 } ],
 "tasks": [ { "id": 1, "title": "Call mum", "status_id": 1, "due": 20790, "due_time": 1080,
              "created": 1798255529600, "updated": 1798255529600 } ]
}
```

- After `settings` comes a list for each of the [tables](#the-tables), with an object for each row.
- A setting is a letter for its type and the value: `i` a number, `b` true or false, `s` text.
- It never holds the backup password or the PIN of the app lock.
- `attachments` lists the attached files, but the files themselves aren't in it. After restoring one, tasks and notes are
  complete, while photos, files and drawings are missing. Use a full backup to move to another phone.

The example above is a whole file that the app restores, so a script can make one too. It needs `format`, `statuses` with
at least one status (`name`, `color`, `kind`), and `tasks`, each with `title`, `status_id`, `created` and `updated`. Other
columns and lists can be left out and get their usual values. **A restore replaces everything in the app**, so make a full
backup first.

## The tables

The same in `tasks.db` and in the JSON file. Three things hold everywhere:
- **A day** (`due`, `start`, `target`, `day`) is the number of days since 1 January 1970. −1 is no day.
- **A moment** (`created`, `completed`, `deleted`, `remind_at`, `done_at`, `at` and so on) is milliseconds since 1970, in
  UTC. 0 is never. A row with `deleted` over 0 is in the trash.
- **A colour** is a signed 32-bit ARGB number. In Python, `f"#{color & 0xFFFFFF:06x}"` turns it into a usual one.

| Table | What it holds | Worth knowing |
|---|---|---|
| `tasks` | tasks | see below |
| `statuses` | the columns of the board | `kind`: 0 to do, 1 in progress, 2 waiting, 3 done, 4 cancelled |
| `projects`, `tags` | projects and tags | `archived` is 1 for a hidden project |
| `task_tags` | which task has which tag | |
| `task_deps` | which task waits | `task_id` waits for `depends_on` |
| `subtasks` | subtasks | `done` is 0 or 1 |
| `events` | the activity of a task | `kind`: 0 created, 1 new status, 2 time tracked (seconds), 3 back from the trash, 4 repeated. `value` says which or how much |
| `attachments` | attached files | belongs to `task_id`, or to `note_id` when that isn't 0 |
| `notes` | everything on the Notes page | `kind`: 0 checklist, 1 note, 2 thought, 3 drawing. `pinned` is the star of a thought |
| `note_items` | items of checklists | ticked when `done_at` isn't 0. `qty` and `price` are for shopping lists |
| `goals` | goals | `target` is a day |
| `habits` | habits | `days` adds up 1 for Monday, 2 Tuesday, 4 Wednesday, … 64 Sunday. `target` is how often a day, `remind` a minute of the day |
| `habit_log` | how often a habit was done on a `day` | |
| `custom_fields` | own fields | `kind`: 0 text, 1 number, 2 money, 3 phone, 4 link |
| `rules` | automatic rules | `cond`: 0 tag, 1 project, 2 priority, 3 word in the title, 4 status. `act`: 0 priority, 1 tag, 2 project, 3 due, 4 pin, 5 reminder, 6 alarm, 7 status |
| `backup_settings` | the settings, only in a full backup | `pref.` and the name of the setting |

Columns of `tasks` that don't explain themselves:

| Column | Meaning |
|---|---|
| `priority` | 0 none, 1 low, 2 medium, 3 high, 4 urgent |
| `project_id`, `goal_id` | 0 is none |
| `due_time` | minute of the day in the phone's time zone (1080 is 18:00), −1 is all day |
| `remind_offset` | minutes before the due time. −1: at the moment in `remind_at`, or no reminder when that is 0 |
| `reminders` | more reminders, in minutes before: `10,60` |
| `alarm`, `nag` | 1 rings like an alarm; remind again every so many minutes until done |
| `estimate`, `spent` | minutes, but **seconds** for `spent` |
| `timer_start` | when the running timer was started, 0 is not running |
| `fields` | own fields by their id: `{"1":"450"}` |
| `repeat` | how it repeats, empty for not at all: see below |

| `repeat` | Means |
|---|---|
| `D:3` | every 3 days |
| `W:1:9` | every week on Monday and Thursday (1 + 8, as for habits; 0 is the weekday of the due date) |
| `M:1:31` | every month on that day; 31 is always the last, and 0 the day of the due date |
| `Y:1` | every year |
| `D:7;after` | counted from the day it was finished, not from its due date |

## Drawings

A drawing is a row in `notes` with two attached files: `drawing.png`, the picture, and `drawing.json`, its lines, which the
app needs to go on with it.

```json
{"version": 1, "w": 1200, "h": 2000, "paper": 3,
 "strokes": [[0, -15656921, 120, "3100 9700 100 4200 9750 85"]]}
```

- `paper`: 0 plain, 1 lined, 2 squared, 3 dotted.
- A stroke is its tool, colour, width × 10 and points. The tools are 0 pen, 1 highlighter, 2 eraser, 3 line, 4 rectangle,
  5 ellipse, and 6 for *Start over*.
- Each point is three numbers: x × 10, y × 10, and the part of the width in percent (how hard the pen was pressed).

## Size limits

| What | Limit |
|---|---|
| A backup file to restore | 200 MB |
| The database in a full backup, or a JSON file | 64 MB (tens of thousands of tasks) |
| One attached file | 25 MB |

**A backup can be made larger than 200 MB, but the app won't restore it.** Photos take about 0.5 MB each, so that is some
400 photos, or 8 files of the largest size. The file is also read into memory in one piece, so a phone with little memory
may give up earlier. **Restore backup** shows the size of each backup in your folder: look there now and then if you
attach many files.

If one is already too large, nothing in it is lost:
1. Unzip it on a computer (first [decrypt it](#password-protected-files) if it has a password). All attached files are in
   the folder `attachments`.
2. Restore `tasks.db` from it with **Restore backup**, like any other backup file. Every task, note, thought and setting
   comes back. Attached files are missing, and drawings are listed but can't be opened.
