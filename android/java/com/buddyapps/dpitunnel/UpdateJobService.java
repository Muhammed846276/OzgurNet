package com.buddyapps.dpitunnel;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Arka planda periyodik sürüm kontrolü. */
public class UpdateJobService extends JobService {
    @Override public boolean onStartJob(JobParameters params) {
        UpdateChecker.check(this, new Runnable() {
            @Override public void run() { jobFinished(params, false); }
        });
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        return false;
    }
}
