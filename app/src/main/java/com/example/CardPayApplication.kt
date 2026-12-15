package com.example

import android.app.Application
import android.util.Log
import androidx.work.Configuration
import com.example.data.local.CardPayDatabase
import com.example.data.preferences.UserPreferencesRepository
import com.example.data.repository.CardPayRepository
import com.example.data.security.EncryptedBackupManager
import com.example.notifications.BillReminderWorker
import com.example.notifications.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class CardPayApplication : Application(), Configuration.Provider {
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(Log.INFO)
            .build()

    val database by lazy { CardPayDatabase.getInstance(this) }
    val repository by lazy { CardPayRepository(database, this) }
    val preferencesRepository by lazy { UserPreferencesRepository(this) }
    val encryptedBackupManager by lazy { EncryptedBackupManager(this) }

    override fun onCreate() {
        super.onCreate()
        NotificationHelper.ensureNotificationChannel(this)
        runCatching { BillReminderWorker.scheduleReminders(this) }

        applicationScope.launch {
            repository.seedSampleDataIfEmpty()
            repository.refreshAllBillStatuses()
        }
    }
}
