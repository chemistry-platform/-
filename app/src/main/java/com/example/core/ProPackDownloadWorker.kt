package com.example.core

import android.content.Context
import android.util.Log
import androidx.annotation.VisibleForTesting
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.AlMakhzanjiApplication
import com.example.BuildConfig

class ProPackDownloadWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as? AlMakhzanjiApplication)?.appContainer
            ?: return Result.success()
        return executeAutoDownload(
            settingsPreferences = container.userSettingsPreferences,
            offlinePackManager = container.offlinePackManager,
            runAttemptCount = runAttemptCount
        )
    }

    companion object {
        private const val TAG = "ProPackDownloadWorker"

        @VisibleForTesting
        internal suspend fun executeAutoDownload(
            settingsPreferences: UserSettingsPreferences,
            offlinePackManager: OfflinePackManager,
            runAttemptCount: Int = 0
        ): Result {
            if (!settingsPreferences.autoDownloadPacksOnWifi.value) {
                return Result.success()
            }
            if (AppUpdateManager.parseRepoOwnerAndName(BuildConfig.GITHUB_REPO) == null) {
                return Result.success()
            }
            if (offlinePackManager.state.value is OfflinePackState.Downloading) {
                return Result.success()
            }

            val outcome = offlinePackManager.downloadOrUpdateSuspend(forceDownload = false)
            return if (outcome.isSuccess) {
                Result.success()
            } else {
                Log.w(TAG, "ProPackDownloadWorker attempt $runAttemptCount failed", outcome.exceptionOrNull())
                if (runAttemptCount < 3) Result.retry() else Result.failure()
            }
        }
    }
}
