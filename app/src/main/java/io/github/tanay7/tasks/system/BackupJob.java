package io.github.tanay7.tasks.system;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/**
 * Makes the automatic backups as a job, which Android lets finish (up to about ten minutes). Without
 * one the app is frozen some seconds after it was left: too soon for a backup with many photos.
 */
public final class BackupJob extends JobService {

    /** The app was left; or a scheduled backup is due. */
    static final int LEFT = 1, DUE = 2;

    static void start(Context c, int what) {
        JobScheduler js = c.getSystemService(JobScheduler.class);
        JobInfo job = new JobInfo.Builder(what, new ComponentName(c, BackupJob.class)).setOverrideDeadline(0).build();
        if (js == null || js.schedule(job) != JobScheduler.RESULT_SUCCESS) {
            // better than nothing: enough for a small backup
            Context app = c.getApplicationContext();
            new Thread(() -> run(app, what), "backup").start();
        }
    }

    static void run(Context c, int what) {
        if (what == LEFT) AutoBackup.runIfChanged(c);
        else AlarmReceiver.scheduledBackup(c);
    }

    @Override
    public boolean onStartJob(JobParameters p) {
        Context app = getApplicationContext();
        new Thread(() -> {
            try {
                run(app, p.getJobId());
            } finally {
                jobFinished(p, false);
            }
        }, "backup").start();
        return true;
    }

    /** Android needs the phone for something else: once more later (when it still has to be made). */
    @Override
    public boolean onStopJob(JobParameters p) {
        return true;
    }
}
