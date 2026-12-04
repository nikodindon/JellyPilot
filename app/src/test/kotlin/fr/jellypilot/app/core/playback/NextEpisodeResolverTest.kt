package fr.jellypilot.app.core.playback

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
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NextEpisodeResolverTest {
    @Test
    fun `specials do not automatically jump into the regular seasons`() =
        runBlocking {
            val special = episode.copy(parentId = "specials", parentIndexNumber = 0)
            coEvery { items.detail("current") } returns AppResult.Success(special)
            coEvery { items.children("specials") } returns AppResult.Success(listOf(special))
            coEvery { items.children("series") } returns
                AppResult.Success(listOf(season("specials", 0), season("season1", 1)))
            assertNull((resolver.next("current") as AppResult.Success).data)
            coVerify(exactly = 0) { items.children("season1") }
        }

    private val items = mockk<ItemRepository>()
    private val owner = Session("https://example.com", "Server", "10.11.11", "user", "user", "test", "fake-token")
    private var active = owner
    private val sessions =
        mockk<SessionManager> {
            every { current() } answers { active }
            every { require() } answers
                { active }
        }
    private val resolver = NextEpisodeResolver(items, sessions)
    private val episode =
        MediaItem(
            "current",
            "Current",
            MediaKind.Episode,
            indexNumber = 1,
            parentIndexNumber = 1,
            parentId = "season1",
            seriesId = "series",
        )

    private fun season(
        id: String,
        number: Int,
    ) = MediaItem(id, id, MediaKind.Season, indexNumber = number)

    @Test
    fun `next episode stays in season and does not skip watched entries`() =
        runBlocking {
            val next = episode.copy(id = "next", indexNumber = 2, played = true)
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } returns AppResult.Success(listOf(next, episode))
            assertEquals(next, (resolver.next("current") as AppResult.Success).data)
            coVerify(exactly = 0) { items.children("series") }
        }

    @Test
    fun `crosses season boundary and skips empty seasons but not into specials`() =
        runBlocking {
            val next = episode.copy(id = "season3-first", indexNumber = 1, parentIndexNumber = 3, parentId = "season3")
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } returns AppResult.Success(listOf(episode))
            coEvery { items.children("series") } returns
                AppResult.Success(
                    listOf(season("specials", 0), season("season3", 3), season("season1", 1), season("season2", 2)),
                )
            coEvery { items.children("season2") } returns AppResult.Success(emptyList())
            coEvery { items.children("season3") } returns AppResult.Success(listOf(next))
            assertEquals(next, (resolver.next("current") as AppResult.Success).data)
            coVerify(exactly = 0) { items.children("specials") }
        }

    @Test
    fun `last series episode stops without wrapping to first season`() =
        runBlocking {
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } returns AppResult.Success(listOf(episode))
            coEvery { items.children("series") } returns AppResult.Success(listOf(season("season1", 1)))
            assertNull((resolver.next("current") as AppResult.Success).data)
        }

    @Test
    fun `missing current episode cannot cause an arbitrary jump`() =
        runBlocking {
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } returns AppResult.Success(emptyList())
            assertEquals(AppError.NotFound, (resolver.next("current") as AppResult.Failure).error)
            coVerify(exactly = 0) { items.children("series") }
        }

    @Test
    fun `an unavailable season is retryable rather than silently skipped`() =
        runBlocking {
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } returns AppResult.Success(listOf(episode))
            coEvery { items.children("series") } returns
                AppResult.Success(listOf(season("season1", 1), season("season2", 2)))
            coEvery { items.children("season2") } returns AppResult.Failure(AppError.Network)
            assertEquals(AppError.Network, (resolver.next("current") as AppResult.Failure).error)
        }

    @Test
    fun `account changes stop traversal before querying another source`() =
        runBlocking {
            coEvery { items.detail("current") } returns AppResult.Success(episode)
            coEvery { items.children("season1") } coAnswers {
                active = owner.copy(userId = "other")
                AppResult.Success(listOf(episode))
            }
            assertEquals(AppError.Unauthorized, (resolver.next("current") as AppResult.Failure).error)
            coVerify(exactly = 0) { items.children("series") }
        }
}
