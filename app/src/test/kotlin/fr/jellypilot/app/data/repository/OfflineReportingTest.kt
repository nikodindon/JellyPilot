package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.domain.model.PlaybackMode
import fr.jellypilot.app.domain.model.PlaybackPlan
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Test

class OfflineReportingTest {
    @Test
    fun `local playback never reports start progress or stop to jellyfin`() {
        val client = mockk<JellyfinClient>()
        val plan = mockk<PlaybackPlan> { every { offlineDownloadId } returns "local-download" }
        val reporter = PlaybackReporter(client, mockk(), Dispatchers.Unconfined)
        reporter.start(plan, 0L, PlaybackMode.DirectPlay, null, null)
        reporter.progress(plan, 1000L, PlaybackMode.DirectPlay, null, null, false)
        reporter.stop(plan, 2000L)
        coVerify(exactly = 0) { client.api(any(), any()) }
    }
}
