package fr.jellypilot.app.feature.downloads

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class DownloadSlotsTest {
    @Test
    fun `a large batch never transfers more than two files at a time`() =
        runTest {
            val slots = DownloadSlots()
            var active = 0
            var maximum = 0
            var completed = 0
            repeat(30) {
                launch {
                    slots.run {
                        active++
                        maximum = maxOf(maximum, active)
                        delay(10)
                        active--
                        completed++
                    }
                }
            }
            advanceUntilIdle()
            assertEquals(2, maximum)
            assertEquals(30, completed)
        }

    @Test
    fun `cancelling a queued operation does not consume a transfer slot`() =
        runTest {
            val slots = DownloadSlots(1)
            val finish = CompletableDeferred<Unit>()
            val running = launch { slots.run { finish.await() } }
            runCurrent()
            var unwanted = 0
            val queued = launch { slots.run { unwanted++ } }
            runCurrent()
            queued.cancelAndJoin()
            finish.complete(Unit)
            running.join()
            var next = 0
            slots.run { next++ }
            assertEquals(0, unwanted)
            assertEquals(1, next)
        }
}
