package com.example.worker

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.WACleanDatabase
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoCatchManager
import com.example.data.repository.VaultRepository
import com.example.data.scanner.SafScanner
import java.util.concurrent.TimeUnit

/**
 * Battery-efficient periodic WorkManager job for Auto Catch.
 * Never uses foreground services or aggressive polling.
 * Cancelled immediately when the user turns Auto Catch OFF.
 */
class AutoCatchWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        val db = WACleanDatabase.getInstance(applicationContext)
        val repo = VaultRepository(applicationContext, db.vaultDao())
        val scanner = SafScanner(applicationContext)
        val manager = AutoCatchManager(applicationContext, prefs, scanner, repo)
        return runCatching {
            manager.runScanAndSave(sendNotification = true)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "vanishly_auto_catch_scan"

        fun schedule(context: Context) {
            runCatching {
                val constraints = Constraints.Builder()
                    .setRequiresBatteryNotLow(true)
                    .build()
                val request = PeriodicWorkRequestBuilder<AutoCatchWorker>(30, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .build()
                WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }

        fun cancel(context: Context) {
            runCatching {
                WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
            }
        }
    }
}
