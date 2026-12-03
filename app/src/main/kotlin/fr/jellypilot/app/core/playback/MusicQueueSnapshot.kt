package fr.jellypilot.app.core.playback

import kotlinx.serialization.Serializable

/** Local resume data, never streaming URLs, passwords or access tokens. */
@Serializable
data class SavedMusicTrack(
    val id: String,
    val title: String,
    val artist: String? = null,
    val album: String? = null,
    val artworkItemId: String? = null,
    val durationMs: Long = 0L,
    val offlineDownloadId: String? = null,
)

@Serializable
data class MusicQueueSnapshot(
    val serverUrl: String,
    val userId: String,
    val tracks: List<SavedMusicTrack>,
    val index: Int,
    val positionMs: Long,
    val shuffle: Boolean,
    val repeat: Int,
    val shuffleOrder: List<Int> = emptyList(),
) {
    fun belongsTo(
        serverUrl: String,
        userId: String,
    ): Boolean = this.serverUrl == serverUrl && this.userId == userId

    fun isValid(): Boolean =
        tracks.isNotEmpty() &&
            index in tracks.indices &&
            tracks.all { runCatching { java.util.UUID.fromString(it.id) }.isSuccess } &&
            repeat in 0..2 &&
            positionMs >= 0L &&
            (shuffleOrder.isEmpty() || shuffleOrder.sorted() == tracks.indices.toList())
}
