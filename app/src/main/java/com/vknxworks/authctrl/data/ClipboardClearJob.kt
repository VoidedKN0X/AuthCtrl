package com.vknxworks.authctrl.data

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.vknxworks.authctrl.container

/**
 * Clears a copied code when AuthCtrl itself can't: a few seconds after you switch to the app you copied the code for,
 * Android may freeze or end AuthCtrl, and a timer inside it stops with it. The system starts this job all the same.
 */
class ClipboardClearJob : JobService() {
    override fun onStartJob(params: JobParameters?): Boolean {
        container.clipboard.clearIfOurs()
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean = false

    companion object {
        private const val ID = 4201
        /** The system adds a delay of its own (about ten seconds on a Galaxy S9), so nothing is added here. The timer in the app, when it still runs, comes first and cancels the job. */
        private const val AFTER_MS = 0L
        private const val AT_MOST_MS = 1_000L

        fun schedule(context: Context, clearAfterMs: Long) {
            val job = JobInfo.Builder(ID, ComponentName(context, ClipboardClearJob::class.java))
                .setMinimumLatency(clearAfterMs + AFTER_MS)
                .setOverrideDeadline(clearAfterMs + AT_MOST_MS)
                .build()
            runCatching { context.getSystemService(JobScheduler::class.java)?.schedule(job) }
        }

        fun cancel(context: Context) {
            runCatching { context.getSystemService(JobScheduler::class.java)?.cancel(ID) }
        }
    }
}
