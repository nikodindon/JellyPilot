package fr.jellypilot.app.feature.music

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import fr.jellypilot.app.core.datastore.MusicQueueStore
import fr.jellypilot.app.core.playback.MusicQueueSnapshot
import fr.jellypilot.app.core.playback.SavedMusicTrack
import fr.jellypilot.app.core.security.Session
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import okhttp3.HttpUrl.Companion.toHttpUrl

/** Player access stays on main; disk writes are ordered on IO, including the final checkpoint. */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal class MusicQueuePersistence(
    private val settings: MusicQueueStore,
    private val owner: Session,
    private val downloads: fr.jellypilot.app.feature.downloads.DownloadRepository? = null,
) {
    private val writes = Channel<MusicQueueSnapshot?>(Channel.CONFLATED)
    private var tracks = emptyList<SavedMusicTrack>()
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        writer.launch {
            try {
                for (snapshot in writes) {
                    try {
                        if (snapshot == null) settings.clearMusicQueue() else settings.saveMusicQueue(snapshot)
                    } catch (_: java.io.IOException) {
                        // Playback continues.
                    }
                }
            } finally {
                writer.coroutineContext[kotlinx.coroutines.Job]?.cancel()
            }
        }
    }

    suspend fun restore(player: Player) {
        val saved = settings.readMusicQueue() ?: return
        if (!saved.belongsTo(owner.serverUrl, owner.userId) || player.mediaItemCount != 0) return
        val restored =
            saved.tracks.map { track ->
                val media = mediaItem(track, owner)
                if (track.offlineDownloadId == null) {
                    media
                } else {
                    val local = downloads?.local(track.offlineDownloadId) ?: return
                    if (!local.first.belongsTo(owner.serverUrl, owner.userId) || local.first.item.id != track.id) return
                    media
                        .buildUpon()
                        .setUri(local.second)
                        .setMediaMetadata(
                            media.mediaMetadata
                                .buildUpon()
                                .setArtworkUri(
                                    local.first.localArtworkUri?.let(Uri::parse),
                                ).build(),
                        ).build()
                }
            }
        player.setMediaItems(restored, saved.index, saved.positionMs)
        if (saved.shuffleOrder.isNotEmpty() && player is androidx.media3.exoplayer.ExoPlayer) {
            player.setShuffleOrder(
                androidx.media3.exoplayer.source.ShuffleOrder
                    .DefaultShuffleOrder(saved.shuffleOrder.toIntArray(), 0L),
            )
        }
        player.shuffleModeEnabled = saved.shuffle
        player.repeatMode = saved.repeat
        // Never start audio unexpectedly after process death or an app launch.
        player.playWhenReady = false
    }

    fun checkpoint(
        player: Player,
        timelineChanged: Boolean = false,
    ) {
        if (player.mediaItemCount == 0) {
            tracks = emptyList()
            writes.trySend(null)
            return
        }
        if (timelineChanged || tracks.size != player.mediaItemCount) {
            val previous = tracks.associateBy { it.id }
            tracks =
                (0 until player.mediaItemCount).map { index ->
                    val item = player.getMediaItemAt(index)
                    val metadata = item.mediaMetadata
                    val old = previous[item.mediaId]
                    val segments = metadata.artworkUri?.pathSegments.orEmpty()
                    val imageIndex = segments.indexOf("Items")
                    SavedMusicTrack(
                        item.mediaId,
                        metadata.title?.toString().orEmpty(),
                        metadata.artist?.toString(),
                        metadata.albumTitle?.toString() ?: old?.album,
                        segments.getOrNull(imageIndex + 1).takeIf { imageIndex >= 0 },
                        metadata.extras?.getLong("durationMs")?.takeIf { it > 0L } ?: old?.durationMs ?: 0L,
                        metadata.extras?.getString("offlineDownloadId"),
                    )
                }
        }
        val currentIndex = player.currentMediaItemIndex
        player.currentMediaItem?.mediaMetadata?.extras?.getString("offlineDownloadId")?.let {
            downloads?.rememberPosition(it, player.currentPosition.coerceAtLeast(0L))
        }
        tracks.getOrNull(currentIndex)?.let { track ->
            val metadata = player.mediaMetadata
            val updated =
                track.copy(
                    title = metadata.title?.toString() ?: track.title,
                    artist = metadata.artist?.toString() ?: track.artist,
                    album = metadata.albumTitle?.toString() ?: track.album,
                    durationMs = player.duration.takeIf { it > 0L } ?: track.durationMs,
                )
            if (updated != track) tracks = tracks.toMutableList().apply { set(currentIndex, updated) }
        }
        val order = mutableListOf<Int>()
        val timeline = player.currentTimeline
        var index = timeline.getFirstWindowIndex(true)
        while (index != androidx.media3.common.C.INDEX_UNSET && order.size < tracks.size) {
            order.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        writes.trySend(
            MusicQueueSnapshot(
                owner.serverUrl,
                owner.userId,
                tracks,
                player.currentMediaItemIndex.coerceAtLeast(0),
                player.currentPosition.coerceAtLeast(0L),
                player.shuffleModeEnabled,
                player.repeatMode,
                order,
            ),
        )
    }

    fun close(player: Player) {
        checkpoint(player, timelineChanged = true)
        writes.close()
    }

    companion object {
        fun mediaItem(
            track: SavedMusicTrack,
            owner: Session,
        ): MediaItem {
            val base = owner.serverUrl.toHttpUrl()
            val stream =
                base
                    .newBuilder()
                    .addPathSegment("Audio")
                    .addPathSegment(track.id)
                    .addPathSegment("stream")
                    .addQueryParameter("static", "true")
                    .build()
            val artwork =
                track.artworkItemId?.let {
                    base
                        .newBuilder()
                        .addPathSegment("Items")
                        .addPathSegment(it)
                        .addPathSegment("Images")
                        .addPathSegment("Primary")
                        .build()
                        .toString()
                }
            return MediaItem
                .Builder()
                .setMediaId(track.id)
                .setUri(stream.toString())
                .setMediaMetadata(
                    MediaMetadata
                        .Builder()
                        .setTitle(track.title)
                        .setArtist(track.artist)
                        .setAlbumTitle(track.album)
                        .setArtworkUri(artwork?.let(Uri::parse))
                        .setExtras(
                            android.os.Bundle().apply {
                                putLong("durationMs", track.durationMs)
                                putString("offlineDownloadId", track.offlineDownloadId)
                            },
                        ).build(),
                ).build()
        }
    }
}
