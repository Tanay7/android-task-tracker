#!/usr/bin/env bash
# Runs the unit and Robolectric tests without Android Studio or the Android SDK:
#   scripts/test.sh                 all tests
#   scripts/test.sh RepoTest        one class (simple name)
#   SCREENSHOTS=build/screenshots scripts/test.sh ScreensTest   also saves screenshots
# Compiles the app with scripts/build-apks.sh --check, fetches JUnit and Robolectric with Maven
# (from Maven Central) once, then runs JUnit. Robolectric runs the tests on Android 16 (SDK 36),
# the newest it supports.
set -euo pipefail
cd "$(dirname "$0")/.."
ROOT="$PWD"
OUT="$ROOT/build/manual"
TEST="$ROOT/build/test"
LIBS="$TEST/libs"

bash scripts/build-apks.sh --check

if [ ! -f "$LIBS/.done" ]; then
  echo "Fetching test libraries…"
  rm -rf "$LIBS"
  mvn -q -B -f scripts/test-deps.xml dependency:copy-dependencies -DoutputDirectory="$LIBS" -DincludeScope=runtime
  touch "$LIBS/.done"
fi

# where Robolectric finds the app's manifest, resources and assets (as the Android Gradle plugin would say)
mkdir -p "$TEST/config/com/android/tools"
cat > "$TEST/config/com/android/tools/test_config.properties" <<PROPS
android_resource_apk=$OUT/resources.ap_
android_merged_manifest=$OUT/AndroidManifest.xml
android_merged_assets=$ROOT/app/src/main/assets
android_custom_package=io.github.tanay7.tasks
PROPS

echo "Compiling tests…"
rm -rf "$TEST/classes" "$TEST/stubs"
mkdir -p "$TEST/classes" "$TEST/stubs"
# androidx.test:monitor is only on Google's Maven: a few stand-in classes for what Robolectric calls
javac --release 8 -proc:none -nowarn -encoding UTF-8 -cp "$ROOT/.tools/android.jar" -d "$TEST/stubs" \
  $(find scripts/test-stubs -name '*.java') 2>&1 | grep -v -e JAVA_TOOL_OPTIONS -e _JAVA_OPTIONS || true
CP="$OUT/classes:$TEST/stubs:$LIBS/*"
javac --release 8 -proc:none -nowarn -encoding UTF-8 -cp "$CP:$ROOT/.tools/android.jar" -d "$TEST/classes" \
  $(find app/src/test/java -name '*.java') > "$TEST/javac.log" 2>&1 || { grep -v -e _OPTIONS "$TEST/javac.log" >&2; echo "Test compilation failed" >&2; exit 1; }
[ -n "$(find "$TEST/classes" -name '*.class' -print -quit)" ] || { echo "Test compilation failed" >&2; exit 1; }
cp -r app/src/test/resources/. "$TEST/classes/"

if [ $# -gt 0 ]; then
  CLASSES=()
  for name in "$@"; do
    CLASSES+=("$(cd "$TEST/classes" && find . -name "$name.class" | sed 's|^\./||; s|\.class$||; s|/|.|g')")
  done
else
  CLASSES=($(cd "$TEST/classes" && find . -name '*Test.class' | sed 's|^\./||; s|\.class$||; s|/|.|g' | sort))
fi

# several at a time, each group in its own JVM (JOBS=1 for one after the other); the slow ones first, spread out
JOBS="${JOBS:-$(nproc)}"
JOBS_ALL="$JOBS"
[ "$JOBS" -le "${#CLASSES[@]}" ] || JOBS="${#CLASSES[@]}"
# every part gets its share of the MonkeyTest (much the slowest)
MONKEY=($(printf '%s\n' "${CLASSES[@]}" | grep '\.MonkeyTest$' || true))
[ ${#MONKEY[@]} -eq 0 ] || { JOBS="$JOBS_ALL"; CLASSES=($(printf '%s\n' "${CLASSES[@]}" | grep -v '\.MonkeyTest$' || true)); }
SLOW='ScreensTest|DevicesTest|QuickAddTest|LongListsTest|RestoreTest|AttachmentsTest|LockTest'
ORDERED=($(printf '%s\n' "${CLASSES[@]}" | grep -E "\.($SLOW)\$" || true) $(printf '%s\n' "${CLASSES[@]}" | grep -vE "\.($SLOW)\$" || true))
echo "Running $((${#CLASSES[@]} + ${#MONKEY[@]})) test classes in $JOBS part(s)…"
rm -f "$TEST"/part-*.log
PIDS=()
for ((j = 0; j < JOBS; j++)); do
  PART=(${MONKEY[@]+"${MONKEY[@]}"})
  for ((k = j; k < ${#ORDERED[@]}; k += JOBS)); do PART+=("${ORDERED[$k]}"); done
  MONKEY_PART="$j/$JOBS" java -Xmx2g -Djava.awt.headless=true --add-opens=java.base/java.io=ALL-UNNAMED \
    -Drobolectric.logging.enabled=false \
    -cp "$TEST/classes:$TEST/config:$CP:$ROOT/.tools/android.jar" org.junit.runner.JUnitCore "${PART[@]}" > "$TEST/part-$j.log" 2>&1 &
  PIDS+=($!)
done
FAILED=0
for pid in "${PIDS[@]}"; do wait "$pid" || FAILED=1; done
cat "$TEST"/part-*.log | grep -v -e _OPTIONS -e 'Invalid ID 0x00000000'
OK=$(sed -n 's/^OK (\([0-9]*\) tests\{0,1\})$/\1/p' "$TEST"/part-*.log | paste -sd+ | bc)
if [ "$FAILED" = 0 ]; then echo "ALL PASSED (${OK} tests)"; else echo "SOME TESTS FAILED"; exit 1; fi
