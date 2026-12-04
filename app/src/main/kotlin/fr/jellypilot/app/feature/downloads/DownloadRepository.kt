package fr.jellypilot.app.feature.downloads

import android.content.Context
import android.net.Uri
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
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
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
        val entries =
            store.entries
                .map { values ->
                    values.map { it.withLocalArtwork(directory) }
                }.flowOn(Dispatchers.IO)
        private val directory get() = File(context.noBackupFilesDir, "downloads").apply { mkdirs() }
        private val locks = ConcurrentHashMap<String, Mutex>()
        private val writes = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val transfer = DownloadTransfer()
        private val artwork = DownloadArtwork()
        private val enqueueMutex = Mutex()
        private val slots = DownloadSlots()
        private val scheduler = DownloadScheduler(context)

        suspend fun enqueue(
            item: MediaItem,
            unmeteredOnly: Boolean,
        ): String = queue(listOf(item), unmeteredOnly, sessions.require()).ids.single()

        suspend fun enqueueBatch(
            items: List<MediaItem>,
            unmeteredOnly: Boolean,
            serverUrl: String,
            userId: String,
        ): DownloadBatchResult {
            val owner = sessions.require()
            check(owner.serverUrl == serverUrl && owner.userId == userId)
            return queue(items, unmeteredOnly, owner).result
        }

        private suspend fun queue(
            items: List<MediaItem>,
            unmeteredOnly: Boolean,
            owner: Session,
        ): DownloadBatchPlan =
            withContext(Dispatchers.IO) {
                enqueueMutex.withLock {
                    check(
                        sessions.current()?.let {
                            it.serverUrl == owner.serverUrl && it.userId == owner.userId
                        } == true,
                    )
                    require(items.isNotEmpty() && items.all { it.canDownload() })
                    val template =
                        OfflineDownload(
                            "",
                            owner.serverUrl,
                            owner.userId,
                            owner.userName,
                            owner.serverName,
                            items.first(),
                            unmeteredOnly,
                        )
                    val plan =
                        planDownloadBatch(
                            template,
                            items,
                            entries.first(),
                        ) { validDownloadFile(it, mediaFile(directory, it.id, false)) }
                    // Finish the local enqueue transaction even if its detail screen closes midway.
                    withContext(NonCancellable) {
                        store.putAll(plan.entries)
                        plan.entries.forEach { entry ->
                            try {
                                scheduler.enqueue(entry)
                            } catch (_: IllegalStateException) {
                                workerFailed(entry.id)
                            }
                        }
                    }
                    plan
                }
            }

        suspend fun retry(id: String) {
            val entry = owned(id) ?: return
            store.update(id) { it.copy(status = DownloadStatus.Queued, failure = null) }
            scheduler.enqueue(entry)
        }

        suspend fun cancel(id: String) {
            if (owned(id) == null) return
            store.update(id) { it.copy(status = DownloadStatus.Cancelled) }
            scheduler.cancel(id)
        }

        suspend fun retryArtwork(id: String) {
            val entry = owned(id)?.takeIf { it.status == DownloadStatus.Ready } ?: return
            store.update(id) { it.copy(artworkStatus = ArtworkStatus.Queued) }
            try {
                scheduler.enqueue(entry)
            } catch (failure: IllegalStateException) {
                store.update(id) { it.copy(artworkStatus = ArtworkStatus.Failed) }
                throw failure
            }
        }

        suspend fun cancelPending(ids: List<String>) =
            withContext(Dispatchers.IO + NonCancellable) {
                val owner = sessions.require()
                store.cancelActive(owner.serverUrl, owner.userId, ids.toSet()).forEach(scheduler::cancel)
            }

        suspend fun delete(id: String) =
            withContext(Dispatchers.IO + NonCancellable) {
                if (owned(id) == null) return@withContext
                withContext(Dispatchers.Main) {
                    fr.jellypilot.app.feature.music.MusicService
                        .stopOfflineDownload(id)
                }
                store.update(id) { it.copy(status = DownloadStatus.Deleting) }
                scheduler.cancel(id)
                mutex(id).withLock {
                    try {
                        (
                            listOf(mediaFile(directory, id, true), mediaFile(directory, id, false)) +
                                artworkFiles(directory, id)
                        ).forEach {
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
                val media = mediaFile(directory, id, false)
                if (entry.status != DownloadStatus.Ready || !validDownloadFile(entry, media)) {
                    if (entry.status ==
                        DownloadStatus.Ready
                    ) {
                        store.update(id) { it.copy(status = DownloadStatus.Failed, failure = DownloadFailure.Missing) }
                    }
                    return@withContext null
                }
                entry.withLocalArtwork(directory) to Uri.fromFile(media)
            }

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
        ): Boolean = slots.run { transferLocked(id, onProgress) }

        private suspend fun transferLocked(
            id: String,
            onProgress: suspend (OfflineDownload) -> Unit,
        ): Boolean =
            mutex(id).withLock {
                val entry = store.find(id) ?: return@withLock true
                if (entry.status == DownloadStatus.Cancelled ||
                    entry.status == DownloadStatus.Deleting
                ) {
                    return@withLock true
                }
                val owner = credentials(entry)
                if (entry.status == DownloadStatus.Ready) {
                    if (owner != null) {
                        artwork.cache(directory, entry, owner, store) { credentials(entry) != null }
                    } else {
                        store.update(id) { it.copy(artworkStatus = ArtworkStatus.Failed) }
                    }
                    return@withLock true
                }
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
                        mediaFile(directory, id, true),
                        mediaFile(directory, id, false),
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
                    if (store.find(id)?.status == DownloadStatus.Ready) {
                        artwork.cache(directory, entry, owner, store) { credentials(entry) != null }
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

        private fun mutex(id: String): Mutex = locks.getOrPut(id) { Mutex() }
    }

private fun mediaFile(
    directory: File,
    id: String,
    partial: Boolean,
): File {
    require(UUID.fromString(id).toString() == id)
    return File(directory, id + if (partial) ".part" else ".media")
}
