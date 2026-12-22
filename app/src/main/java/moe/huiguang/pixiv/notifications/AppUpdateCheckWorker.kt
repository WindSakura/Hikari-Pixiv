/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 */
package moe.huiguang.pixiv.notifications

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import moe.huiguang.pixiv.App
import moe.huiguang.pixiv.BuildConfig
import moe.huiguang.pixiv.data.net.AppUpdateService
import moe.huiguang.pixiv.data.net.UpdateCheckResult
import moe.huiguang.pixiv.data.store.SettingsState
import java.util.Calendar
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Periodic low-overhead release check via [AppUpdateService] that posts an
 * update notification when a newer GitHub release is available and not skipped.
 */
class AppUpdateCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        val container = app.container
        if (!container.notifications.canPostNotifications()) {
            return Result.success()
        }
        val state = container.settings.current
        if (!state.welcomeAccepted || !state.notifAppUpdate) {
            return Result.success()
        }
        if (state.notifQuietHours) {
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            if (NotificationPollPolicy.isInQuietHours(hour)) {
                return Result.success()
            }
        }
        if (state.notifWifiOnly && !isOnUnmeteredNetwork(applicationContext)) {
            return Result.success()
        }

        val result = runCatching {
            AppUpdateService().checkForUpdate(BuildConfig.VERSION_NAME)
        }.getOrNull() ?: return Result.success()

        if (result is UpdateCheckResult.UpdateAvailable) {
            val release = result.release
            if (release.tagName != state.skippedUpdateTag) {
                val localized = release.releaseNotesFor(Locale.getDefault().toLanguageTag())
                val summary = localized.lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
                container.notifications.postAppUpdateNotification(release.tagName, summary)
            }
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "hikari_app_update_check"

        private fun isOnUnmeteredNetwork(context: Context): Boolean {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network)
            if (caps != null) {
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
            }
            return !cm.isActiveNetworkMetered
        }

        fun syncSchedule(context: Context, state: SettingsState) {
            syncSchedule(
                context = context,
                enabled = state.welcomeAccepted && state.notifAppUpdate,
                wifiOnly = state.notifWifiOnly,
            )
        }

        fun syncSchedule(context: Context, enabled: Boolean, wifiOnly: Boolean = false) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        fun schedule(context: Context) = syncSchedule(context, enabled = true)
    }
}
