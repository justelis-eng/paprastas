package lt.justas.paprastas;

import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;

/** Hourly background work: alerts and update checks. Survives reboots. */
public class AlertJob extends JobService {
    private static final int JOB_ID = 1;

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Prefs.load(getApplicationContext());
                    Volumes.maxAll(getApplicationContext());
                    Alerts.runChecks(getApplicationContext());
                } catch (Throwable ignored) {
                }
                jobFinished(params, false);
            }
        }).start();
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        return true;
    }

    /** Schedules the hourly job once (no-op if already scheduled). */
    static void ensureScheduled(Context c) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (JobInfo j : js.getAllPendingJobs()) {
                if (j.getId() == JOB_ID) return;
            }
            JobInfo job = new JobInfo.Builder(JOB_ID, new ComponentName(c, AlertJob.class))
                    .setPeriodic(60 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Throwable ignored) {
        }
    }
}
