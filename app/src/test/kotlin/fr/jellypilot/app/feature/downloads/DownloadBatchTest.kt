package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DownloadBatchTest {
    private fun item(
        id: String,
        kind: MediaKind = MediaKind.Audio,
    ) = MediaItem(id, id, kind)

    private val template =
        OfflineDownload("new", "https://server.example", "alice", "Alice", "Server", item("new"), unmeteredOnly = false)

    @Test
    fun `album and season selection filters and deduplicates all returned children`() {
        val children =
            listOf(item("a"), item("a"), item("b"), item("e", MediaKind.Episode), item("other", MediaKind.Other))
        assertEquals(listOf("a", "b"), downloadChildren(MediaKind.Album, children).map { it.id })
        assertEquals(listOf("e"), downloadChildren(MediaKind.Season, children).map { it.id })
        assertTrue(downloadChildren(MediaKind.Series, children).isEmpty())
    }

    @Test
    fun `only missing failed or cancelled files are added and resumable identity survives`() {
        val states =
            listOf(
                DownloadStatus.Ready,
                DownloadStatus.Queued,
                DownloadStatus.Running,
                DownloadStatus.Cancelled,
                DownloadStatus.Failed,
                DownloadStatus.Deleting,
            )
        val existing =
            states.mapIndexed { index, state ->
                template.copy(
                    id = "download-$index",
                    item = item("$index"),
                    status = state,
                    bytes = 123L,
                    etag = "validator",
                    positionMs = 45L,
                )
            }
        val plan = planDownloadBatch(template, existing.map { it.item } + item("new"), existing) { true }
        assertEquals(DownloadBatchResult(3, 4), plan.result)
        val resumed = plan.entries.single { it.item.id == "3" }
        assertEquals("download-3", resumed.id)
        assertEquals(123L, resumed.bytes)
        assertEquals("validator", resumed.etag)
        assertEquals(45L, resumed.positionMs)
        assertEquals(DownloadStatus.Queued, resumed.status)
        assertFalse(resumed.unmeteredOnly)
    }

    @Test
    fun `a ready index entry whose file is missing is queued again`() {
        val ready = template.copy(status = DownloadStatus.Ready)
        val plan = planDownloadBatch(template, listOf(ready.item, ready.item), listOf(ready)) { false }
        assertEquals(DownloadBatchResult(1, 0), plan.result)
        assertEquals(ready.id, plan.entries.single().id)
    }

    @Test
    fun `another account with the same media id does not suppress a new download`() {
        val foreign = template.copy(serverUrl = "https://other.example", status = DownloadStatus.Ready)
        val otherUser = template.copy(userId = "bob", status = DownloadStatus.Ready)
        val plan = planDownloadBatch(template, listOf(template.item), listOf(foreign, otherUser)) { true }
        assertEquals(1, plan.entries.size)
        assertEquals(template.serverUrl, plan.entries.single().serverUrl)
        assertEquals(template.userId, plan.entries.single().userId)
    }
}
