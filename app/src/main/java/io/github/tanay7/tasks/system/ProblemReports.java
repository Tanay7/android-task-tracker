package io.github.tanay7.tasks.system;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.os.Build;

import java.io.File;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Problem reports, as in File Explorer: a crash in the app's code is written down as it happens,
 * and "not responding" or native crashes come from Android's exit records at the next start. They
 * stay on the phone (the app has no internet permission); the next start offers the newest one,
 * to share with an app of the user's choice. Reports hold the stack trace and the phone model,
 * never tasks.
 */
public final class ProblemReports {

    public static final class Report {
        public final File file;
        public final long time;
        public final String title;

        Report(File file, long time, String title) {
            this.file = file;
            this.time = time;
            this.title = title;
        }

        public String text() {
            try {
                return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            } catch (Exception e) {
                return title;
            }
        }
    }

    static final int KEEP = 20;
    private static final long WEEK = 7 * 86_400_000L;

    private ProblemReports() {}

    private static File dir(Context c) {
        return new File(c.getFilesDir(), "problem-reports");
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("problem_reports", Context.MODE_PRIVATE);
    }

    /** Writes down crashes on any thread, then lets Android close the app as usual. */
    public static void install(Context context) {
        final Context app = context.getApplicationContext();
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, e) -> {
            try {
                record(app, thread, e);
            } catch (Throwable ignored) {
                // never in the way of the crash itself
            }
            if (previous != null) previous.uncaughtException(thread, e);
        });
    }

    /** Writes down a crash (from the handler above). */
    static void record(Context app, Thread thread, Throwable e) {
        long now = System.currentTimeMillis();
        StringWriter trace = new StringWriter();
        e.printStackTrace(new PrintWriter(trace));
        save(app, now, "crash", "Task Tracker closed unexpectedly (" + e.getClass().getSimpleName() + ")",
                header(app, now, Application.getProcessName(), thread.getName()) + trace);
    }

    /** Turns Android's records of freezes and native crashes into reports (call off the main thread). */
    public static void collectExits(Context c) {
        ActivityManager am = c.getSystemService(ActivityManager.class);
        if (am == null) return;
        SharedPreferences p = prefs(c);
        long seen = p.getLong("exits_seen", 0);
        List<ApplicationExitInfo> infos;
        try {
            infos = am.getHistoricalProcessExitReasons(null, 0, 16);
        } catch (RuntimeException e) {
            return;
        }
        List<Long> written = new ArrayList<>();
        for (Report r : list(c)) written.add(r.time);
        long newest = seen;
        for (ApplicationExitInfo info : infos) {
            newest = Math.max(newest, info.getTimestamp());
            if (info.getTimestamp() <= seen || info.getTimestamp() < System.currentTimeMillis() - WEEK) continue;
            String kind, what;
            switch (info.getReason()) {
                case ApplicationExitInfo.REASON_ANR: kind = "anr"; what = "stopped responding and was closed"; break;
                case ApplicationExitInfo.REASON_CRASH_NATIVE: kind = "native"; what = "closed unexpectedly (native crash)"; break;
                case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE: kind = "start"; what = "couldn't start"; break;
                case ApplicationExitInfo.REASON_CRASH: {
                    boolean already = false;
                    for (long t : written) if (Math.abs(t - info.getTimestamp()) < 15_000) already = true;
                    if (already) continue;
                    kind = "crash";
                    what = "closed unexpectedly";
                    break;
                }
                default: continue;
            }
            String details = "";
            if (info.getReason() == ApplicationExitInfo.REASON_ANR) {
                try (InputStream in = info.getTraceInputStream()) {
                    if (in != null) details = anrSummary(new String(readUpTo(in, 4 << 20), StandardCharsets.UTF_8));
                } catch (Exception ignored) {
                    // no trace
                }
            }
            save(c, info.getTimestamp(), kind, "Task Tracker " + what, header(c, info.getTimestamp(), info.getProcessName(), null)
                    + "Android's record: " + (info.getDescription() != null ? info.getDescription() : "—")
                    + " (status " + info.getStatus() + ")\n\n" + (details.isEmpty() ? "Android kept no further details." : details));
        }
        if (newest > seen) p.edit().putLong("exits_seen", newest).apply();
    }

    private static byte[] readUpTo(InputStream in, int max) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while (out.size() < max && (n = in.read(buf)) > 0) out.write(buf, 0, Math.min(n, max - out.size()));
        return out.toByteArray();
    }

    /** The useful part of an ANR trace: its subject and what the main thread was doing. */
    static String anrSummary(String trace) {
        StringBuilder out = new StringBuilder();
        String[] lines = trace.split("\n");
        for (String l : lines) {
            if (l.startsWith("Subject:")) {
                out.append(l).append("\n\n");
                break;
            }
        }
        boolean main = false;
        int taken = 0;
        for (String l : lines) {
            if (l.startsWith("\"main\"")) main = true;
            else if (main && l.trim().isEmpty()) break;
            if (main && taken++ < 60) out.append(l).append('\n');
        }
        return out.toString().trim();
    }

    /** Saved reports, newest first. */
    public static List<Report> list(Context c) {
        List<Report> out = new ArrayList<>();
        File[] files = dir(c).listFiles();
        if (files == null) return out;
        for (File f : files) {
            String name = f.getName();
            int dash = name.indexOf('-');
            long time;
            try {
                time = Long.parseLong(dash > 0 ? name.substring(0, dash) : "x");
            } catch (NumberFormatException e) {
                continue;
            }
            String title = "Problem";
            try (java.io.BufferedReader r = Files.newBufferedReader(f.toPath(), StandardCharsets.UTF_8)) {
                String first = r.readLine();
                if (first != null) title = first;
            } catch (Exception ignored) {
                // the name will do
            }
            out.add(new Report(f, time, title));
        }
        Collections.sort(out, (a, b) -> Long.compare(b.time, a.time));
        return out;
    }

    /** The newest report from the last week not offered yet, or null. */
    public static Report unseen(Context c) {
        long shown = prefs(c).getLong("shown_up_to", 0);
        for (Report r : list(c)) {
            if (r.time > shown && r.time > System.currentTimeMillis() - WEEK) return r;
        }
        return null;
    }

    public static void markSeen(Context c, Report r) {
        SharedPreferences p = prefs(c);
        p.edit().putLong("shown_up_to", Math.max(r.time, p.getLong("shown_up_to", 0))).apply();
    }

    public static void deleteAll(Context c) {
        for (Report r : list(c)) //noinspection ResultOfMethodCallIgnored
            r.file.delete();
    }

    private static void save(Context c, long time, String kind, String title, String body) {
        File d = dir(c);
        //noinspection ResultOfMethodCallIgnored
        d.mkdirs();
        try {
            Files.write(new File(d, time + "-" + kind + ".txt").toPath(), (title + "\n" + body).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return;
        }
        List<Report> all = list(c);
        for (int i = KEEP; i < all.size(); i++) //noinspection ResultOfMethodCallIgnored
            all.get(i).file.delete();
    }

    private static String header(Context c, long time, String process, String thread) {
        String version = "?";
        long code = 0;
        try {
            PackageInfo pkg = c.getPackageManager().getPackageInfo(c.getPackageName(), 0);
            version = pkg.versionName;
            code = pkg.getLongVersionCode();
        } catch (Exception ignored) {
            // unknown
        }
        return "Time: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, Locale.US).format(new Date(time)) + "\n"
                + "App: Task Tracker " + version + " (" + code + ")\n"
                + "Android: " + Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")\n"
                + "Device: " + Build.MANUFACTURER + " " + Build.MODEL + "\n"
                + "Process: " + process + (thread != null ? ", thread \"" + thread + "\"" : "") + "\n\n";
    }
}
