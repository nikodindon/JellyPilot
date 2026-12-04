package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.SearchAccount
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class PlaylistRepositoryTest {
    private val playlistId = "00000000-0000-0000-0000-000000000001"
    private val trackId = "00000000-0000-0000-0000-000000000002"
    private val userId = "00000000-0000-0000-0000-000000000003"

    @Test
    fun `whole playlist deletion verifies type and never deletes an ordinary media file`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(json("""{"Id":"$trackId","Name":"Track","Type":"Audio"}"""))
                val (repository, owner) = fixture(server)
                val result = repository.delete(owner, trackId) as AppResult.Failure
                assertEquals(AppError.NotFound, result.error)
                assertEquals(1, server.requestCount)
                assertEquals("GET", server.takeRequest().method)
            }
        }

    @Test
    fun `verified playlist deletion targets only the playlist`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(json("""{"Id":"$playlistId","Name":"List","Type":"Playlist"}"""))
                server.enqueue(MockResponse().setResponseCode(204))
                val (repository, owner) = fixture(server)
                assertTrue(repository.delete(owner, playlistId) is AppResult.Success)
                server.takeRequest()
                val request = server.takeRequest()
                assertEquals("DELETE", request.method)
                assertTrue(request.path.orEmpty().contains(playlistId))
            }
        }

    private fun fixture(server: MockWebServer): Pair<PlaylistRepository, SearchAccount> {
        val session =
            Session(server.url("/").toString().trimEnd('/'), "Test", "10.11.11", userId, "User", "device", "fake-token")
        val sdk =
            createJellyfin {
                context = mockk(relaxed = true)
                clientInfo = ClientInfo("Test", "1")
                deviceInfo =
                    DeviceInfo("test", "test")
            }
        val client =
            mockk<JellyfinClient> {
                coEvery { api(session.serverUrl, session.token) } returns
                    sdk.createApi(baseUrl = session.serverUrl, accessToken = session.token)
            }
        val sessions = mockk<SessionManager> { every { current() } returns session }
        return PlaylistRepository(client, sessions, Dispatchers.IO) to
            SearchAccount(session.serverUrl, session.userId, "Test", "User")
    }

    private fun json(body: String) = MockResponse().setHeader("Content-Type", "application/json").setBody(body)

    private fun entry(entryId: String) =
        """{"Id":"$trackId","Name":"Track","Type":"Audio","PlaylistItemId":"$entryId"}"""

    @Test
    fun `creation is explicitly private and owned by the active user`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(json("""{"Id":"$playlistId"}"""))
                val (repository, owner) = fixture(server)
                val result = repository.create(owner, "  Private list  ") as AppResult.Success
                assertEquals(playlistId, result.data)
                val request = server.takeRequest()
                val body = request.body.readUtf8()
                assertEquals("POST", request.method)
                assertTrue(body.contains("\"IsPublic\":false"))
                assertTrue(body.contains(userId))
                assertTrue(body.contains("Private list"))
                assertTrue(request.headers.joinToString().contains("fake-token"))
            }
        }

    @Test
    fun `duplicate media keep their distinct entry ids and playlist order across pages`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(json("""{"Items":[${entry("entry-a")}],"TotalRecordCount":2,"StartIndex":0}"""))
                server.enqueue(json("""{"Items":[${entry("entry-b")}],"TotalRecordCount":2,"StartIndex":1}"""))
                val (repository, owner) = fixture(server)
                val response = repository.tracks(owner, playlistId)
                assertTrue(response is AppResult.Success, response.toString())
                val result = response as AppResult.Success
                assertEquals(listOf(trackId, trackId), result.data.map { it.id })
                assertEquals("0", server.takeRequest().requestUrl?.queryParameter("startIndex"))
                assertEquals("1", server.takeRequest().requestUrl?.queryParameter("startIndex"))
            }
        }

    @Test
    fun `remove and reorder address playlist entry ids rather than media ids`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(204))
                server.enqueue(MockResponse().setResponseCode(204))
                val (repository, owner) = fixture(server)
                repository.remove(owner, playlistId, "entry-b")
                repository.move(owner, playlistId, "entry-a", 4)
                val remove = server.takeRequest()
                val move = server.takeRequest()
                assertEquals("DELETE", remove.method)
                assertTrue(remove.path.orEmpty().contains("entry-b"))
                assertTrue(move.path.orEmpty().contains("entry-a"))
                assertFalse(remove.path.orEmpty().contains(trackId))
            }
        }

    @Test
    fun `account mismatch rejects all writes before any network call`() =
        runBlocking {
            MockWebServer().use { server ->
                val (repository, owner) = fixture(server)
                val wrong = owner.copy(userId = "someone-else")
                val results =
                    listOf(
                        repository.create(wrong, "List"),
                        repository.add(wrong, playlistId, listOf(trackId)),
                        repository.remove(wrong, playlistId, "entry"),
                        repository.move(wrong, playlistId, "entry", 0),
                    )
                assertTrue(results.all { it is AppResult.Failure && it.error == AppError.Unauthorized })
                assertEquals(0, server.requestCount)
            }
        }

    @Test
    fun `access denial and interrupted pagination do not become empty success`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(403).setBody("{}"))
                server.enqueue(json("""{"Items":[],"TotalRecordCount":2,"StartIndex":0}"""))
                val (repository, owner) = fixture(server)
                assertTrue(repository.add(owner, playlistId, listOf(trackId)) is AppResult.Failure)
                assertTrue(repository.tracks(owner, playlistId) is AppResult.Failure)
            }
        }
}
