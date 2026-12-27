package com.example.worker

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import com.example.data.local.WACleanDatabase
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoCatchManager
import com.example.data.repository.VaultRepository
import com.example.data.scanner.SafScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Battery-friendly periodic JobService for Auto Catch using Android's native JobScheduler.
 * Zero WorkManager dependency and zero foreground service / extra permissions required.
 */
class AutoCatchJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        runningJob = serviceScope.launch {
            val needsReschedule = runCatching {
                val appCtx = applicationContext
                val prefs = AppPreferences(appCtx)
                val db = WACleanDatabase.getInstance(appCtx)
                val repo = VaultRepository(appCtx, db.vaultDao())
                val scanner = SafScanner(appCtx)
                val manager = AutoCatchManager(appCtx, prefs, scanner, repo)
                manager.runScanAndSave(sendNotification = true)
                false
            }.getOrDefault(true)
            jobFinished(params, needsReschedule)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val JOB_ID = 4201
        private const val PERIODIC_INTERVAL_MILLIS = 30L * 60L * 1000L // 30 minutes

        fun schedule(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
                if (scheduler.allPendingJobs.any { it.id == JOB_ID }) return
                val component = ComponentName(context, AutoCatchJobService::class.java)
                val builder = JobInfo.Builder(JOB_ID, component)
                    .setPeriodic(PERIODIC_INTERVAL_MILLIS)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    builder.setRequiresBatteryNotLow(true)
                }
                scheduler.schedule(builder.build())
            }
        }

        fun cancel(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(JobScheduler::class.java) ?: return
                scheduler.cancel(JOB_ID)
            }
        }
    }
}
