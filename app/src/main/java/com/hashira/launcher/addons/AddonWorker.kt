package com.hashira.launcher.addons

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Background check, only for add-ons that ask to notify about a change.
 * The other add-ons are checked while the launcher is visible.
 */
class AddonWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = AddonRepository(applicationContext)
        repo.list().filter { it.notify != null && !repo.isPaused(it.id) }.forEach { repo.run(it, foreground = false) }
        return Result.success()
    }
}

object AddonScheduler {
    private const val NAME = "hashira_addons"

    /** Schedules (or cancels) the periodic check. WorkManager requires a minimum of 15 minutes. */
    fun apply(context: Context, needed: Boolean) {
        val wm = WorkManager.getInstance(context)
        if (!needed) {
            wm.cancelUniqueWork(NAME)
            return
        }
        val request = PeriodicWorkRequestBuilder<AddonWorker>(15, TimeUnit.MINUTES).build()
        wm.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
