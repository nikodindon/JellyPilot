package fr.jellypilot.app.feature.music

import androidx.lifecycle.SavedStateHandle
import fr.jellypilot.app.MainDispatcherExtension
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.data.repository.PlaylistEntry
import fr.jellypilot.app.data.repository.PlaylistPage
import fr.jellypilot.app.data.repository.PlaylistRepository
import fr.jellypilot.app.data.repository.PlaylistSummary
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@ExtendWith(MainDispatcherExtension::class)
class PlaylistViewModelTest {
    private val owner = SearchAccount("https://example.com", "user", "Server", "User")
    private val playlist = PlaylistSummary("playlist", "My list")
    private val track = MediaItem("track", "Track", MediaKind.Audio)
    private val repository =
        mockk<PlaylistRepository> {
            every { owner() } returns owner
            coEvery { list(owner, 0) } returns AppResult.Success(PlaylistPage(listOf(playlist), 1))
        }
    private val items = mockk<ItemRepository>()

    @Test
    fun `duplicate media occurrences remain distinct and removing one reloads the server list`() =
        runTest {
            val first = PlaylistEntry("entry-a", track)
            val second = PlaylistEntry("entry-b", track)
            coEvery { repository.entries(owner, playlist.id, 0) } returns
                AppResult.Success(PlaylistPage(listOf(first, second), 2))
            val vm = PlaylistViewModel(SavedStateHandle(), repository, items)
            advanceUntilIdle()
            vm.select(playlist)
            advanceUntilIdle()
            assertEquals(2, vm.state.value.entries.size)
            coEvery { repository.remove(owner, playlist.id, second.entryId) } returns AppResult.Success(Unit)
            coEvery { repository.entries(owner, playlist.id, 0) } returns
                AppResult.Success(PlaylistPage(listOf(first), 1))
            vm.remove(second)
            advanceUntilIdle()
            assertEquals(listOf(first), vm.state.value.entries)
            coVerify(exactly = 1) { repository.remove(owner, playlist.id, "entry-b") }
        }

    @Test
    fun `failed mutation keeps visible entries and is never automatically retried`() =
        runTest {
            val entry = PlaylistEntry("entry", track)
            coEvery { repository.entries(owner, playlist.id, 0) } returns
                AppResult.Success(PlaylistPage(listOf(entry), 1))
            coEvery { repository.remove(any(), any(), any()) } returns AppResult.Failure(AppError.Network)
            val vm = PlaylistViewModel(SavedStateHandle(), repository, items)
            advanceUntilIdle()
            vm.select(playlist)
            advanceUntilIdle()
            vm.remove(entry)
            advanceUntilIdle()
            assertTrue(vm.state.value.mutationFailed)
            assertEquals(listOf(entry), vm.state.value.entries)
            coVerify(exactly = 1) { repository.remove(any(), any(), any()) }
        }

    @Test
    fun `busy creation cannot submit twice`() =
        runTest {
            coEvery { repository.entries(owner, "new-id", 0) } returns AppResult.Success(PlaylistPage(emptyList(), 0))
            coEvery { repository.create(owner, "New") } coAnswers {
                delay(1000)
                AppResult.Success("new-id")
            }
            val vm = PlaylistViewModel(SavedStateHandle(), repository, items)
            advanceUntilIdle()
            vm.create("New")
            vm.create("New")
            advanceUntilIdle()
            assertFalse(vm.state.value.busy)
            assertEquals(
                "new-id",
                vm.state.value.selected
                    ?.id,
            )
            coVerify(exactly = 1) { repository.create(owner, "New") }
        }

    @Test
    fun `adding is explicit and retains the original album id for server expansion`() =
        runTest {
            val album = track.copy(id = "album", kind = MediaKind.Album)
            coEvery { items.detail("album") } returns AppResult.Success(album)
            coEvery { repository.add(owner, playlist.id, listOf("album")) } returns AppResult.Success(Unit)
            val vm = PlaylistViewModel(SavedStateHandle(mapOf("addItemId" to "album")), repository, items)
            advanceUntilIdle()
            coVerify(exactly = 0) { repository.add(any(), any(), any()) }
            vm.add(playlist)
            advanceUntilIdle()
            assertTrue(vm.state.value.added)
            coVerify(exactly = 1) { repository.add(owner, playlist.id, listOf("album")) }
        }
}
