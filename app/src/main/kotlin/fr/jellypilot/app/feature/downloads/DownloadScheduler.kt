package fr.jellypilot.app.feature.downloads

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

internal class DownloadScheduler(
    private val context: Context,
) {
    fun enqueue(entry: OfflineDownload) {
        val request =
            OneTimeWorkRequestBuilder<DownloadWorker>()
                .setInputData(workDataOf("id" to entry.id))
                .setConstraints(
                    Constraints
                        .Builder()
                        .setRequiredNetworkType(
                            if (entry.unmeteredOnly) NetworkType.UNMETERED else NetworkType.CONNECTED,
                        ).build(),
                ).build()
        WorkManager.getInstance(context).enqueueUniqueWork(name(entry.id), ExistingWorkPolicy.REPLACE, request)
    }

    fun cancel(id: String) {
        WorkManager.getInstance(context).cancelUniqueWork(name(id))
    }

    private fun name(id: String) = "offline-$id"
}
