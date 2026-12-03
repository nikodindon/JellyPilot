package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.serialization.Serializable

@Serializable
enum class DownloadStatus { Queued, Running, Ready, Failed, Cancelled, Deleting }

@Serializable
enum class DownloadFailure { Network, Access, Missing, Storage, Server, Unsupported }

@Serializable
data class OfflineDownload(
    val id: String,
    val serverUrl: String,
    val userId: String,
    val userName: String,
    val serverName: String,
    val item: MediaItem,
    val unmeteredOnly: Boolean = true,
    val status: DownloadStatus = DownloadStatus.Queued,
    val bytes: Long = 0L,
    val total: Long? = null,
    val etag: String? = null,
    val failure: DownloadFailure? = null,
    val positionMs: Long = 0L,
) {
    fun belongsTo(
        url: String,
        user: String,
    ): Boolean = serverUrl == url && userId == user
}

internal fun MediaItem.canDownload(): Boolean =
    kind == MediaKind.Movie || kind == MediaKind.Episode || kind == MediaKind.Audio
