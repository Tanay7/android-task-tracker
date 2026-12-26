# Working on the app

How the code is put together, how to make common changes, and how to release a version. For setting up and building, see
[Building](../README.md#building), and for what each test covers, [Tests](../README.md#tests).

- [How it is put together](#how-it-is-put-together)
- [Common changes](#common-changes)
- [Tests: useful switches](#tests-useful-switches)
- [Pictures in the docs](#pictures-in-the-docs)
- [Release a version](#release-a-version)
- [What the tests can't show](#what-the-tests-cant-show)

## How it is put together

- **Plain Java, no libraries.** Only the Android framework: no AndroidX, no Kotlin, no layout files. Only the tests use
  libraries (JUnit and Robolectric). `scripts/build-apks.sh` compiles with `--release 8`, so the code keeps to the Java 8
  language.
- **`data/` holds everything that is kept.** All reads and writes go through `Repo` and its parts (`Notes`, `Habits`,
  `Goals`, `Rules`). Screens never write SQL.
- **`ui/` builds its views in code** with the helpers in `Kit` and `Ui`. The six main pages are `Page` objects in
  `MainActivity`; the other screens are activities, nearly all of them based on `BaseActivity`.
- **`system/` is what Android calls**: alarms, notifications, widgets and Quick Settings buttons.
- **A change tells the screens.** `Repo` calls its listeners after each change, and the screens, reminders and widgets read
  again what they show.
- **Logic without Android** (`QuickParse`, `Recurrence`, `Stats`, `TaskQuery`, `Search`) stays free of Android classes, so
  plain JUnit can test it.

## Common changes

**A text.** All of them are in `app/src/main/res/values/strings.xml`. The app is in English only.

**A setting.** Add a getter and a setter in `Prefs`, and a line in its `SETTINGS` list with the type and the allowed range.
Without that line, backups don't carry it. Secrets go in `SECRET` too, which keeps them out of the readable backup. Then add
the row in `SettingsActivity`, and a line in the guide's topic `settings`.

**A table or column.** In `Db`:
1. Raise `VERSION`.
2. Add a `create…` method that is safe to run twice, and call it from both `onCreate` and `onUpgrade`.
3. Add a new table to `TABLES` in `Backup`, or the readable backup leaves it out. Full backups have it anyway.
4. Test the update from an old database, as `NotesTest` does.
5. Describe it in [Data and backup files](data-and-backups.md#the-tables), and note the database version in the
   [changelog](../CHANGELOG.md).

Older versions of the app then refuse the new backups, instead of losing half of them.

**A screen.** Put the activity in the manifest with `android:exported="false"`, and add it to the lists in `MonkeyTest` and
`ScreensTest`.

**A permission.** `ManifestTest` holds the exact list and fails on any other. Add the reason to
[Privacy and permissions](../README.md#privacy-and-permissions). `INTERNET` stays out: that the app can't go online is a
promise to its users.

**The guide.** Its text is `app/src/main/res/raw/guide.txt`; the first lines there explain the marks. Write names of buttons
as `{name_of_the_string}`, so that they always match the app. Then make the copy in `docs/guide.md` again:

```sh
UPDATE_DOCS=1 scripts/test.sh GuideDocTest
```

Don't change `docs/guide.md` by hand. The test fails when it differs from the app's text, or when the README names another
number of topics.

## Tests: useful switches

| Command | Does |
|---|---|
| `scripts/build-apks.sh --check` | only compiles: the fastest check |
| `scripts/test.sh NotesTest SearchTest` | only these classes |
| `JOBS=1 scripts/test.sh` | one part after the other, for a computer with little memory |
| `SCREENSHOTS=build/screenshots scripts/test.sh ScreensTest` | also saves pictures of the screens |
| `MONKEY_ONLY='Settings,Main:0,Thoughts@empty' scripts/test.sh MonkeyTest` | taps through only these screens; `@empty` is the app without data |
| `UPDATE_DOCS=1 scripts/test.sh GuideDocTest` | writes `docs/guide.md` |

`scripts/test.sh` empties `build/manual`, so build the APK after the tests, not before.

## Pictures in the docs

They are made from the screenshots of the tests, with made-up data. Run the tests with `SCREENSHOTS=build/screenshots`, put
the ones you need next to each other, and save them in `docs/`. Never use pictures from a phone with real tasks on it.

## Release a version

1. Raise the version in **both** `scripts/build-apks.sh` (`VERSION_CODE`, `VERSION_NAME`) and `app/build.gradle`
   (`versionCode`, `versionName`). The code goes up by one each time, or Android won't install the update.
2. Add the version to the [changelog](../CHANGELOG.md), and the number of tests to the README if it changed.
3. Run all tests: `scripts/test.sh`
4. Build it: `KEYSTORE_PASS=… scripts/build-apks.sh`
5. Check what came out:
   ```sh
   .tools/aapt2 dump badging build/manual/TaskTracker.apk | grep "^package\|dkVersion:\|uses-permission"
   ```
6. Install it over the version before, on a phone, and see that the tasks are still there.

**Keep the signing key.** `~/.task-tracker/release.jks` and its password aren't in the repository, and must never be. Android
installs an update only when it is signed with the same key. Without it, everyone has to remove the app, install the new one
and restore a backup. So keep a copy of both in a safe place.

## What the tests can't show

They run on a computer, with a stand-in for Android 16. Try these on a phone before a release:
- reminders and alarms with the screen off, and after a restart
- a stylus: pressure, its button, and the hand on the screen
- the PDF file and printing
- fingerprint and face unlock
- the widgets and Quick Settings buttons on the home screen of that phone
- Android 17, which the test library doesn't know yet
