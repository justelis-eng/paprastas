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
    private static final int CMD_JOB_ID = 2; // every 15 min: commands from ntfy (Remote)

    @Override
    public boolean onStartJob(final JobParameters params) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Prefs.load(getApplicationContext());
                    Volumes.maxAll(getApplicationContext());
                    Remote.ensureStream(getApplicationContext()); // restarts the live connection if the app was closed
                    if (params.getJobId() == CMD_JOB_ID) Remote.poll(getApplicationContext());
                    else Alerts.runChecks(getApplicationContext());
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
        schedule(c, JOB_ID, 60);
        schedule(c, CMD_JOB_ID, 15);
    }

    private static void schedule(Context c, int id, int minutes) {
        try {
            JobScheduler js = (JobScheduler) c.getSystemService(Context.JOB_SCHEDULER_SERVICE);
            for (JobInfo j : js.getAllPendingJobs()) {
                if (j.getId() == id) return;
            }
            JobInfo job = new JobInfo.Builder(id, new ComponentName(c, AlertJob.class))
                    .setPeriodic(minutes * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build();
            js.schedule(job);
        } catch (Throwable ignored) {
        }
    }
}
