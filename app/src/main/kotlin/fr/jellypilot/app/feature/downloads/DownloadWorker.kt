package fr.jellypilot.app.feature.downloads

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import fr.jellypilot.app.R

@EntryPoint
@InstallIn(SingletonComponent::class)
interface DownloadWorkerDependencies {
    fun downloads(): DownloadRepository
}

class DownloadWorker(
    context: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("id") ?: return Result.failure()
        val repository =
            EntryPointAccessors
                .fromApplication(
                    applicationContext,
                    DownloadWorkerDependencies::class.java,
                ).downloads()
        return try {
            setForeground(notification(null))
            val done = repository.transfer(id) { setForeground(notification(it)) }
            if (done || runAttemptCount >= MAX_RETRIES) {
                Result.success()
            } else {
                repository.awaitingRetry(id)
                Result.retry()
            }
        } catch (
            cancelled: kotlinx.coroutines.CancellationException,
        ) {
            throw cancelled
        } catch (
            _: IllegalStateException,
        ) {
            repository.workerFailed(id)
            Result.failure()
        } catch (
            _: SecurityException,
        ) {
            repository.workerFailed(id)
            Result.failure()
        }
    }

    private fun notification(entry: OfflineDownload?): ForegroundInfo {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL,
                applicationContext.getString(R.string.downloads_title),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
        val notification =
            NotificationCompat
                .Builder(applicationContext, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(
                    entry?.item?.name ?: applicationContext.getString(R.string.downloads_title),
                ).setContentText(applicationContext.getString(R.string.download_status_running))
                .setOngoing(true)
                .setProgress(
                    PERCENT,
                    if (entry?.total != null &&
                        entry.total > 0
                    ) {
                        ((entry.bytes * PERCENT) / entry.total).toInt()
                    } else {
                        0
                    },
                    entry?.total == null,
                ).build()
        val notificationId = NOTIFICATION_BASE + (id.hashCode() and ID_MASK)
        return if (Build.VERSION.SDK_INT >=
            Build.VERSION_CODES.Q
        ) {
            ForegroundInfo(notificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val MAX_RETRIES = 2
        const val NOTIFICATION_BASE = 1000
        const val ID_MASK = 0xffff
        const val PERCENT = 100
    }
}
