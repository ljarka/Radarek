package com.github.ljarka.radarek

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.github.ljarka.radarek.core.data.AlertNotifications
import com.github.ljarka.radarek.core.data.AppScope
import com.github.ljarka.radarek.core.data.ScanScheduler
import com.github.ljarka.radarek.core.data.SettingsRepository
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@HiltAndroidApp
class MainApplication :
    Application(),
    Configuration.Provider {
    @Inject lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var notifications: AlertNotifications

    @Inject lateinit var scheduler: ScanScheduler

    @Inject lateinit var settings: SettingsRepository

    @Inject @AppScope
    lateinit var scope: CoroutineScope

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        notifications.createChannels()
        scope.launch { scheduler.schedule(settings.current()) }
    }
}
