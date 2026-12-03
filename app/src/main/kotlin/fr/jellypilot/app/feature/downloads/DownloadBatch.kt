package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import java.io.File
import java.util.UUID

internal fun MediaItem.isDownloadGroup(): Boolean = kind == MediaKind.Album || kind == MediaKind.Season

internal fun validDownloadFile(
    entry: OfflineDownload,
    file: File,
): Boolean = file.isFile && file.length() == entry.bytes && entry.bytes > 0L

internal fun downloadChildren(
    kind: MediaKind,
    children: List<MediaItem>,
): List<MediaItem> {
    val expected =
        when (kind) {
            MediaKind.Album -> MediaKind.Audio
            MediaKind.Season -> MediaKind.Episode
            else -> return emptyList()
        }
    return children.filter { it.kind == expected }.distinctBy { it.id }
}

data class DownloadBatchResult(
    val added: Int,
    val skipped: Int,
)

internal data class DownloadBatchPlan(
    val entries: List<OfflineDownload>,
    val ids: List<String>,
) {
    val result: DownloadBatchResult get() = DownloadBatchResult(entries.size, ids.size - entries.size)
}

/** Planning is side-effect-free, so a preview or a failed confirmation never starts a download. */
internal fun planDownloadBatch(
    template: OfflineDownload,
    items: List<MediaItem>,
    existing: List<OfflineDownload>,
    readyFileValid: (OfflineDownload) -> Boolean,
): DownloadBatchPlan {
    val scoped = existing.filter { it.belongsTo(template.serverUrl, template.userId) }.associateBy { it.item.id }
    val entries = mutableListOf<OfflineDownload>()
    val ids =
        items.filter { it.canDownload() }.distinctBy { it.id }.map { item ->
            val old = scoped[item.id]
            val skip =
                when (old?.status) {
                    DownloadStatus.Queued, DownloadStatus.Running, DownloadStatus.Deleting -> true
                    DownloadStatus.Ready -> readyFileValid(old)
                    else -> false
                }
            val id = old?.id ?: UUID.randomUUID().toString()
            if (!skip) {
                entries.add(
                    template.copy(
                        id = id,
                        status = DownloadStatus.Queued,
                        failure = null,
                        item = item.copy(posterUrl = null, backdropUrl = null, overview = null, people = emptyList()),
                        bytes = old?.bytes ?: 0L,
                        total = old?.total,
                        etag = old?.etag,
                        positionMs = old?.positionMs ?: 0L,
                    ),
                )
            }
            id
        }
    return DownloadBatchPlan(entries, ids)
}
