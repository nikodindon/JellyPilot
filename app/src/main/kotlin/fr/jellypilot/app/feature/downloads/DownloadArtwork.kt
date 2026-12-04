package fr.jellypilot.app.feature.downloads

import android.graphics.BitmapFactory
import android.net.Uri
import fr.jellypilot.app.core.network.ImageUrls
import fr.jellypilot.app.core.security.Session
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit

/** Small, optional sidecar. Never follows redirects or accepts an image from a different server. */
internal class DownloadArtwork(
    private val transfer: DownloadTransfer =
        DownloadTransfer(
            OkHttpClient
                .Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(ARTWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(ARTWORK_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .callTimeout(ARTWORK_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .build(),
        ),
    private val validate: (File) -> Boolean = ::validArtworkImage,
) {
    suspend fun cache(
        directory: File,
        entry: OfflineDownload,
        owner: Session,
        store: DownloadStore,
        authorized: () -> Boolean,
    ) {
        store.update(entry.id) { it.copy(artworkStatus = ArtworkStatus.Loading) }
        try {
            val ready = fetch(directory, entry, owner, authorized)
            store.update(entry.id) { it.copy(artworkStatus = if (ready) ArtworkStatus.Ready else ArtworkStatus.Failed) }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) { store.update(entry.id) { it.copy(artworkStatus = ArtworkStatus.Queued) } }
            throw cancelled
        } catch (_: SecurityException) {
            store.update(entry.id) { it.copy(artworkStatus = ArtworkStatus.Failed) }
        } catch (_: IllegalArgumentException) {
            store.update(entry.id) { it.copy(artworkStatus = ArtworkStatus.Failed) }
        }
    }

    suspend fun fetch(
        directory: File,
        entry: OfflineDownload,
        owner: Session,
        authorized: () -> Boolean,
    ): Boolean =
        withContext(Dispatchers.IO) {
            if (!entry.belongsTo(owner.serverUrl, owner.userId) || !authorized()) return@withContext false
            val files = artworkFiles(directory, entry.id)
            val complete = files.first()
            if (complete.isFile &&
                complete.length() in 1..MAX_ARTWORK_BYTES &&
                validate(complete)
            ) {
                return@withContext true
            }
            val raw =
                entry.item.posterUrl ?: entry.item.backdropUrl ?: fallbackArtworkUrl(entry) ?: return@withContext false
            if (!ImageUrls.belongsToServer(raw, owner.serverUrl)) return@withContext false
            val base = raw.toHttpUrlOrNull() ?: return@withContext false
            val url =
                base
                    .newBuilder()
                    .removeAllQueryParameters("api_key")
                    .removeAllQueryParameters("access_token")
                    .setQueryParameter("maxWidth", "512")
                    .setQueryParameter("maxHeight", "768")
                    .setQueryParameter("quality", "85")
                    .setQueryParameter("format", "Jpg")
                    .build()
                    .toString()
            val partial = files[1]
            val staging = files[2]
            try {
                partial.delete()
                staging.delete()
                if (!authorized()) return@withContext false
                transfer.run(
                    url,
                    mapOf(
                        "Authorization" to ImageUrls.authHeader(owner.token, owner.deviceId, owner.deviceName),
                    ),
                    partial,
                    staging,
                    null,
                    available = {
                        minOf(
                            directory.usableSpace,
                            STORAGE_RESERVE + MAX_ARTWORK_BYTES - partial.length(),
                        )
                    },
                    progress = { if (!authorized()) throw IOException("Artwork account unavailable") },
                )
                if (!authorized() ||
                    staging.length() !in 1..MAX_ARTWORK_BYTES ||
                    !validate(staging)
                ) {
                    return@withContext false
                }
                staging.renameTo(complete)
            } catch (_: IOException) {
                false
            } finally {
                partial.delete()
                staging.delete()
            }
        }
}

internal const val MAX_ARTWORK_BYTES = 2L * 1024 * 1024
private const val ARTWORK_TIMEOUT_SECONDS = 4L
private const val ARTWORK_CALL_TIMEOUT_SECONDS = 8L
private const val STORAGE_RESERVE = 64L * 1024 * 1024
private const val MAX_ARTWORK_DIMENSION = 2048

private fun fallbackArtworkUrl(entry: OfflineDownload): String? {
    val itemId =
        if (entry.item.kind ==
            fr.jellypilot.app.domain.model.MediaKind.Audio
        ) {
            entry.item.albumId ?: entry.item.id
        } else {
            entry.item.id
        }
    return entry.serverUrl
        .toHttpUrlOrNull()
        ?.newBuilder()
        ?.addPathSegment("Items")
        ?.addPathSegment(itemId)
        ?.addPathSegment("Images")
        ?.addPathSegment("Primary")
        ?.build()
        ?.toString()
}

internal fun OfflineDownload.withLocalArtwork(directory: File): OfflineDownload {
    val image =
        runCatching { artworkFiles(directory, id).first() }.getOrNull()?.takeIf {
            it.isFile && it.length() in 1..MAX_ARTWORK_BYTES && validArtworkImage(it)
        }
    return copy(
        localArtworkUri = image?.let { Uri.fromFile(it).toString() },
        artworkStatus =
            if (image == null &&
                artworkStatus == ArtworkStatus.Ready
            ) {
                ArtworkStatus.Missing
            } else {
                artworkStatus
            },
    )
}

internal fun artworkFiles(
    directory: File,
    id: String,
): List<File> {
    require(UUID.fromString(id).toString() == id)
    return listOf(".artwork", ".artwork.part", ".artwork.staged").map { File(directory, id + it) }
}

internal fun validArtworkImage(file: File): Boolean {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    val dimensions = bounds.outWidth in 1..MAX_ARTWORK_DIMENSION && bounds.outHeight in 1..MAX_ARTWORK_DIMENSION
    return dimensions && bounds.outMimeType in listOf("image/jpeg", "image/png", "image/webp")
}
