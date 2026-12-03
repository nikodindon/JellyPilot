package fr.jellypilot.app.feature.downloads

import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** Shared across all workers in this process, including single-item downloads. */
internal class DownloadSlots(
    limit: Int = 2,
) {
    private val slots = Semaphore(limit)

    suspend fun <T> run(block: suspend () -> T): T = slots.withPermit { block() }
}
