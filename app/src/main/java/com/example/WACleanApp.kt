package com.example

import android.app.Application
import com.example.data.local.WACleanDatabase
import com.example.data.preferences.AppPreferences
import com.example.data.repository.AutoCatchManager
import com.example.data.repository.DocOrganizerRepository
import com.example.data.repository.VaultRepository
import com.example.data.scanner.SafScanner
import com.example.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WACleanApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // Lazy thread-safe initialization keeps cold-start main thread lightweight
    val preferences: AppPreferences by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AppPreferences(this)
    }
    val database: WACleanDatabase by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        WACleanDatabase.getInstance(this)
    }
    val vaultRepository: VaultRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        VaultRepository(this, database.vaultDao())
    }
    val docOrganizerRepository: DocOrganizerRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        DocOrganizerRepository(this, database.docOrganizerDao(), preferences)
    }
    val safScanner: SafScanner by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        SafScanner(this)
    }
    val autoCatchManager: AutoCatchManager by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        AutoCatchManager(this, preferences, safScanner, vaultRepository)
    }

    override fun onCreate() {
        super.onCreate()
        // Move notification channel creation off the main thread
        appScope.launch {
            NotificationHelper.ensureChannels(this@WACleanApp)
        }
    }
}
