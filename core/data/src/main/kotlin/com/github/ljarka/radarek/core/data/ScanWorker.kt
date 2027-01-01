package com.github.ljarka.radarek.core.data

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Background check of everything that is watched. Sources report their own failures, so it never retries. */
@HiltWorker
class ScanWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted parameters: WorkerParameters,
    private val engine: ScanEngine,
    private val ideas: IdeaRepository,
    private val stays: StayChecker,
    private val scheduler: ScanScheduler,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val unfinished = engine.scan(checkNow = inputData.getBoolean(CHECK_NOW, false)) { progress ->
            setProgress(workDataOf(DONE to progress.done, TOTAL to progress.total, LABEL to progress.label))
        }
        stays.check()
        ideas.sync()
        val visits = inputData.getInt(VISITS, 0)
        if (unfinished && visits < MAX_VISITS) scheduler.comeBack(visits + 1)
        return Result.success()
    }

    companion object {
        const val CHECK_NOW = "check_now"
        const val DONE = "done"
        const val TOTAL = "total"
        const val LABEL = "label"

        /** How many times in a row the worker came back for a long search. */
        const val VISITS = "visits"
        private const val MAX_VISITS = 6
    }
}

/** The "check now" button: waiting for a network, or running with progress. Null when idle. */
data class ManualScan(val waiting: Boolean, val progress: ScanProgress?)

@Singleton
class ScanScheduler @Inject constructor(@ApplicationContext context: Context) {
    private val workManager by lazy { WorkManager.getInstance(context) }

    fun schedule(settings: AppSettings) {
        val network = if (settings.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<ScanWorker>(settings.scanIntervalHours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    /** Asked for by the user, so it also runs on mobile data. */
    fun scanNow() {
        val request = OneTimeWorkRequestBuilder<ScanWorker>()
            .setInputData(workDataOf(ScanWorker.CHECK_NOW to true))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniqueWork(MANUAL, ExistingWorkPolicy.KEEP, request)
    }

    /** Collects what the server is still searching for, long before the next periodic check. */
    fun comeBack(visit: Int) {
        val request = OneTimeWorkRequestBuilder<ScanWorker>()
            .setInputData(workDataOf(ScanWorker.VISITS to visit))
            .setInitialDelay(COME_BACK_MINUTES, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        workManager.enqueueUniqueWork(COME_BACK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    val manualScan: Flow<ManualScan?> by lazy {
        workManager.getWorkInfosForUniqueWorkFlow(MANUAL).map { infos ->
            infos.firstOrNull { !it.state.isFinished }?.toManualScan()
        }.distinctUntilChanged()
    }

    private fun WorkInfo.toManualScan(): ManualScan {
        val total = progress.getInt(ScanWorker.TOTAL, 0)
        val now =
            ScanProgress(progress.getInt(ScanWorker.DONE, 0), total, progress.getString(ScanWorker.LABEL).orEmpty())
        return ManualScan(waiting = state != WorkInfo.State.RUNNING, progress = now.takeIf { total > 0 })
    }

    private companion object {
        const val PERIODIC = "scan-periodic"
        const val MANUAL = "scan-now"
        const val COME_BACK = "scan-come-back"
        const val COME_BACK_MINUTES = 5L
    }
}
