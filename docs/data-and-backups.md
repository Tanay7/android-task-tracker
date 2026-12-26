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

A `.enc` file is the backup, sealed with AES-256-GCM. A wrong password or a changed file is noticed. The file is sealed in
pieces, so that a large one needs little memory:

| Bytes | What |
|---|---|
| 7 | `TTENC2` and a line feed |
| 4 | rounds of the key derivation, most significant byte first (600,000) |
| 16 | salt |
| 7 | the start of every IV |
| the rest | pieces: 65,536 encrypted bytes (fewer in the last one) and their 16-byte GCM tag |

- The key is PBKDF2-HMAC-SHA256 of the password (UTF-8) with that salt and those rounds, 32 bytes long.
- The 12-byte IV of a piece is the 7 bytes from the start of the file, the number of the piece (4 bytes, from 0), and one
  byte that is 1 for the last piece and 0 for the others. So a piece that is missing or moved is noticed too.
- The first 34 bytes are authenticated with every piece (as associated data).

Versions up to 2.2.0 made files that start with `TTENC1`. They have a 12-byte IV instead of the 7 bytes, and the rest is one
piece. The app still restores them.

You don't need the app to open one, only the password. With Python and `pip install cryptography`, save this as
`decrypt.py`. It reads both kinds:

```python
import getpass, hashlib, sys
from cryptography.hazmat.primitives.ciphers.aead import AESGCM

file = open(sys.argv[1], "rb")
kind = file.read(7)
if kind not in (b"TTENC1\n", b"TTENC2\n"):
    sys.exit("Not a password-protected backup")
old = kind == b"TTENC1\n"
head = kind + file.read(32 if old else 27)
password = getpass.getpass("Backup password: ").encode()
key = AESGCM(hashlib.pbkdf2_hmac("sha256", password, head[11:27], int.from_bytes(head[7:11], "big"), 32))

with open(sys.argv[1].removesuffix(".enc"), "wb") as out:
    if old:
        out.write(key.decrypt(head[27:], file.read(), head))
    else:
        number, piece = 0, file.read(65552)
        while True:
            after = file.read(65552)
            iv = head[27:] + number.to_bytes(4, "big") + (b"\0" if after else b"\1")
            out.write(key.decrypt(iv, piece, head))
            if not after:
                break
            number, piece = number + 1, after
```

`python3 decrypt.py tasks-backup-2026-12-03.zip.enc` writes `tasks-backup-2026-12-03.zip` next to it. If it stops with
`InvalidTag`, the password is wrong or the file is damaged. The new file is no longer protected: delete it when you're
done.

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
| A full backup, with or without a password | none; to restore it, the phone needs about as much free storage as it is large |
| A readable backup (JSON) | 64 MB (tens of thousands of tasks); it isn't made when there is more |
| One attached file | 25 MB |

Photos take about 0.5 MB each, so a backup with 400 photos has some 200 MB. While a backup is made or restored it is never
in memory as a whole. A restore first unpacks all of it next to the app's data and checks it. Only then is anything
replaced. If the storage gets low before that (less than 50 MB would be left), it stops and nothing changes.

**Versions up to 2.2.0** made backups of any size too, but didn't restore files over 200 MB, and could run out of memory
with a password. Those files are fine: update the app and restore them. The exception is a password-protected file made by
those versions, which has to fit in memory as a whole. If the phone can't do it, use `decrypt.py` from
[above](#password-protected-files) on a computer, and restore the `.zip` it writes.
