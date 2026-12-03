package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class DownloadBatchViewModelTest {
    private val catalog = mockk<ItemRepository>()
    private val downloads = mockk<DownloadRepository>()
    private val owner = Session("https://example.com", "Server", "10.11.11", "alice", "Alice", "test", "fake-token")
    private var active = owner
    private val sessions = mockk<SessionManager> { every { current() } answers { active } }
    private val parent = MediaItem("album", "Album", MediaKind.Album)
    private val track = MediaItem("track", "Track", MediaKind.Audio)

    @Test
    fun `preparing all children does not enqueue before explicit confirmation`() =
        runTest {
            coEvery { catalog.children("album") } coAnswers {
                delay(10)
                AppResult.Success(listOf(track, track, track.copy(id = "other")))
            }
            val vm = DownloadBatchViewModel(catalog, downloads, sessions)
            vm.prepare(parent)
            vm.confirm(true)
            advanceUntilIdle()
            assertEquals(
                2,
                vm.preview.value
                    ?.items
                    ?.size,
            )
            coVerify(exactly = 0) { downloads.enqueueBatch(any(), any(), any(), any()) }
            coEvery { downloads.enqueueBatch(any(), false, owner.serverUrl, owner.userId) } returns
                DownloadBatchResult(1, 1)
            vm.confirm(false)
            vm.confirm(false)
            advanceUntilIdle()
            assertEquals(DownloadBatchResult(1, 1), vm.result.value)
            coVerify(exactly = 1) { downloads.enqueueBatch(any(), false, owner.serverUrl, owner.userId) }
        }

    @Test
    fun `dismissing preparation never queues a partial album`() =
        runTest {
            coEvery { catalog.children(any()) } coAnswers {
                delay(1000)
                AppResult.Success(listOf(track))
            }
            val vm = DownloadBatchViewModel(catalog, downloads, sessions)
            vm.prepare(parent)
            vm.dismiss()
            advanceUntilIdle()
            assertNull(vm.preview.value)
            coVerify(exactly = 0) { downloads.enqueueBatch(any(), any(), any(), any()) }
        }

    @Test
    fun `failed or empty lists cannot be confirmed`() =
        runTest {
            coEvery { catalog.children(any()) } returns AppResult.Failure(AppError.Network)
            val vm = DownloadBatchViewModel(catalog, downloads, sessions)
            vm.prepare(parent)
            advanceUntilIdle()
            assertTrue(requireNotNull(vm.preview.value).failed)
            vm.confirm(true)
            coEvery { catalog.children(any()) } returns AppResult.Success(emptyList())
            vm.prepare(parent)
            advanceUntilIdle()
            vm.confirm(true)
            coVerify(exactly = 0) { downloads.enqueueBatch(any(), any(), any(), any()) }
        }

    @Test
    fun `account changes between preview and confirmation are rejected`() =
        runTest {
            coEvery { catalog.children(any()) } returns AppResult.Success(listOf(track))
            val vm = DownloadBatchViewModel(catalog, downloads, sessions)
            vm.prepare(parent)
            advanceUntilIdle()
            active = owner.copy(userId = "bob")
            vm.confirm(true)
            advanceUntilIdle()
            assertTrue(vm.error.value)
            coVerify(exactly = 0) { downloads.enqueueBatch(any(), any(), any(), any()) }
        }
}
