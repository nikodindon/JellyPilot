package fr.jellypilot.app.feature.downloads

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.core.datastore.SavedServer
import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadRepository
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val store: DownloadStore,
        private val sessions: SessionManager,
        private val vault: SavedSessionStore,
    ) {
        val entries = store.entries
        private val directory get() = File(context.noBackupFilesDir, "downloads").apply { mkdirs() }
        private val locks = ConcurrentHashMap<String, Mutex>()
        private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val transfer = DownloadTransfer()

        suspend fun enqueue(
            item: MediaItem,
            unmeteredOnly: Boolean,
        ): String =
            withContext(Dispatchers.IO) {
                require(item.canDownload())
                val owner = sessions.require()
                val existing =
                    entries.first().firstOrNull {
                        it.belongsTo(owner.serverUrl, owner.userId) &&
                            it.item.id == item.id
                    }
                if (existing != null &&
                    existing.status in listOf(DownloadStatus.Queued, DownloadStatus.Running, DownloadStatus.Ready)
                ) {
                    return@withContext existing.id
                }
                val id = existing?.id ?: UUID.randomUUID().toString()
                val metadata = item.copy(posterUrl = null, backdropUrl = null, overview = null, people = emptyList())
                val entry =
                    existing?.copy(status = DownloadStatus.Queued, failure = null, unmeteredOnly = unmeteredOnly)
                        ?: OfflineDownload(
                            id,
                            owner.serverUrl,
                            owner.userId,
                            owner.userName,
                            owner.serverName,
                            metadata,
                            unmeteredOnly,
                        )
                store.put(entry)
                schedule(entry)
                id
            }

        suspend fun retry(id: String) {
            val entry = owned(id) ?: return
            store.update(id) { it.copy(status = DownloadStatus.Queued, failure = null) }
            schedule(entry)
        }

        suspend fun cancel(id: String) {
            if (owned(id) == null) return
            store.update(id) { it.copy(status = DownloadStatus.Cancelled) }
            WorkManager.getInstance(context).cancelUniqueWork(workName(id))
        }

        suspend fun delete(id: String) =
            withContext(Dispatchers.IO + NonCancellable) {
                if (owned(id) == null) return@withContext
                withContext(Dispatchers.Main) {
                    fr.jellypilot.app.feature.music.MusicService
                        .stopOfflineDownload(id)
                }
                store.update(id) { it.copy(status = DownloadStatus.Deleting) }
                WorkManager.getInstance(context).cancelUniqueWork(workName(id))
                mutex(id).withLock {
                    try {
                        listOf(file(id, true), file(id, false)).forEach {
                            if (it.exists() &&
                                !it.delete()
                            ) {
                                throw IOException("Cannot delete local media")
                            }
                        }
                        store.remove(id)
                    } catch (failure: IOException) {
                        store.update(id) { it.copy(status = DownloadStatus.Failed, failure = DownloadFailure.Storage) }
                        throw failure
                    }
                }
            }

        suspend fun local(id: String): Pair<OfflineDownload, Uri>? =
            withContext(Dispatchers.IO) {
                val entry = owned(id) ?: return@withContext null
                val media = file(id, false)
                if (entry.status != DownloadStatus.Ready || !validFile(entry, media)) {
                    if (entry.status ==
                        DownloadStatus.Ready
                    ) {
                        store.update(id) { it.copy(status = DownloadStatus.Failed, failure = DownloadFailure.Missing) }
                    }
                    return@withContext null
                }
                entry to Uri.fromFile(media)
            }

        private fun validFile(
            entry: OfflineDownload,
            file: File,
        ): Boolean = file.isFile && file.length() == entry.bytes && entry.bytes > 0L

        fun rememberPosition(
            id: String,
            positionMs: Long,
        ) {
            writes.launch {
                if (owned(id) !=
                    null
                ) {
                    store.update(id) { it.copy(positionMs = positionMs.coerceAtLeast(0L)) }
                }
            }
        }

        suspend fun playbackPlan(
            id: String,
            itemId: String,
        ): fr.jellypilot.app.core.common.AppResult<fr.jellypilot.app.domain.model.PlaybackPlan> {
            val local =
                local(id)?.takeIf { it.first.item.id == itemId }
                    ?: return fr.jellypilot.app.core.common.AppResult
                        .Failure(fr.jellypilot.app.core.common.AppError.NotFound)
            val entry = local.first
            val item = entry.item
            return fr.jellypilot.app.core.common.AppResult.Success(
                fr.jellypilot.app.domain.model.PlaybackPlan(
                    item.id,
                    item.name,
                    item.seriesName,
                    item.parentIndexNumber,
                    item.indexNumber,
                    entry.id,
                    entry.id,
                    fr.jellypilot.app.domain.model.PlaybackMode.DirectPlay,
                    local.second.toString(),
                    null,
                    fr.jellypilot.app.core.playback.PlaybackMath
                        .ticksToMs(item.runtimeTicks),
                    fr.jellypilot.app.core.playback.PlaybackMath.resumePositionMs(
                        fr.jellypilot.app.core.playback.PlaybackMath
                            .msToTicks(entry.positionMs),
                        item.runtimeTicks,
                    ),
                    emptyList(),
                    emptyList(),
                    null,
                    null,
                    offlineDownloadId = entry.id,
                ),
            )
        }

        /** Returns true on completion, false for a retryable transfer failure. */
        suspend fun transfer(
            id: String,
            onProgress: suspend (OfflineDownload) -> Unit,
        ): Boolean =
            mutex(id).withLock {
                val entry = store.find(id) ?: return@withLock true
                if (entry.status == DownloadStatus.Cancelled ||
                    entry.status == DownloadStatus.Deleting ||
                    entry.status == DownloadStatus.Ready
                ) {
                    return@withLock true
                }
                val owner = credentials(entry)
                if (owner == null) {
                    fail(id, DownloadFailure.Access)
                    return@withLock true
                }
                try {
                    store.update(id) { it.copy(status = DownloadStatus.Running, failure = null) }
                    val url =
                        owner.serverUrl
                            .toHttpUrl()
                            .newBuilder()
                            .addPathSegment("Items")
                            .addPathSegment(entry.item.id)
                            .addPathSegment("Download")
                            .build()
                            .toString()
                    val headers =
                        mapOf(
                            "Authorization" to ImageUrls.authHeader(owner.token, owner.deviceId, owner.deviceName),
                        )
                    transfer.run(
                        url,
                        headers,
                        file(id, true),
                        file(id, false),
                        entry.etag,
                        available = { directory.usableSpace },
                        progress = { progress ->
                            if (credentials(entry) == null) throw DownloadProblem(DownloadFailure.Access)
                            store.update(id) { current ->
                                if (current.status ==
                                    DownloadStatus.Running
                                ) {
                                    current.copy(bytes = progress.bytes, total = progress.total, etag = progress.etag)
                                } else {
                                    current
                                }
                            }
                            store.find(id)?.let { onProgress(it) }
                        },
                    )
                    store.update(id) {
                        if (it.status ==
                            DownloadStatus.Running
                        ) {
                            it.copy(status = DownloadStatus.Ready)
                        } else {
                            it
                        }
                    }
                    true
                } catch (cancelled: CancellationException) {
                    withContext(NonCancellable) {
                        store.update(id) {
                            if (it.status ==
                                DownloadStatus.Running
                            ) {
                                it.copy(status = DownloadStatus.Queued)
                            } else {
                                it
                            }
                        }
                    }
                    throw cancelled
                } catch (problem: DownloadProblem) {
                    fail(id, problem.failure)
                    true
                } catch (_: IOException) {
                    fail(id, DownloadFailure.Network)
                    false
                }
            }

        private suspend fun fail(
            id: String,
            reason: DownloadFailure,
        ) {
            store.update(id) {
                if (it.status == DownloadStatus.Running || it.status == DownloadStatus.Queued) {
                    it.copy(status = DownloadStatus.Failed, failure = reason)
                } else {
                    it
                }
            }
        }

        suspend fun awaitingRetry(id: String) {
            store.update(id) {
                if (it.status ==
                    DownloadStatus.Failed
                ) {
                    it.copy(status = DownloadStatus.Queued, failure = null)
                } else {
                    it
                }
            }
        }

        suspend fun workerFailed(id: String) {
            fail(id, DownloadFailure.Server)
        }

        private suspend fun owned(id: String): OfflineDownload? {
            val owner = sessions.current() ?: return null
            return store.find(id)?.takeIf { it.belongsTo(owner.serverUrl, owner.userId) }
        }

        private fun credentials(entry: OfflineDownload): Session? =
            sessions.current()?.takeIf {
                entry.belongsTo(it.serverUrl, it.userId)
            } ?: vault.read(SavedServer(entry.serverUrl, entry.serverName, entry.userName))?.takeIf {
                entry.belongsTo(it.serverUrl, it.userId)
            }

        private fun schedule(entry: OfflineDownload) {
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
            WorkManager.getInstance(context).enqueueUniqueWork(workName(entry.id), ExistingWorkPolicy.REPLACE, request)
        }

        private fun mutex(id: String): Mutex = locks.getOrPut(id) { Mutex() }

        private fun file(
            id: String,
            partial: Boolean,
        ): File {
            require(UUID.fromString(id).toString() == id)
            return File(directory, id + if (partial) ".part" else ".media")
        }

        private fun workName(id: String) = "offline-$id"
    }
