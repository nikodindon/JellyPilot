package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class MusicBrowseRepositoryTest {
    @Test
    fun `artist and album requests retain the exact library and artist scopes`() =
        runBlocking {
            val server = MockWebServer()
            val artistId = "00000000-0000-0000-0000-000000000004"
            val libraryId = "00000000-0000-0000-0000-000000000003"
            server.enqueue(
                MockResponse().setBody(
                    """
                    {"Items":[{"Id":"$artistId","Name":"Artist","Type":"MusicArtist"}],
                    "TotalRecordCount":1,"StartIndex":0}
                    """.trimIndent(),
                ),
            )
            server.enqueue(MockResponse().setBody("""{"Items":[],"TotalRecordCount":0,"StartIndex":40}"""))
            server.start()
            try {
                val owner =
                    Session(
                        server.url("/").toString().trimEnd('/'),
                        "Server",
                        "10.11.11",
                        "00000000-0000-0000-0000-000000000002",
                        "user",
                        "test",
                        "fake-token",
                    )
                val sessions = mockk<SessionManager> { every { require() } returns owner }
                val sdk =
                    createJellyfin {
                        context = mockk(relaxed = true)
                        clientInfo = ClientInfo("JellyPilotTest", "1")
                        deviceInfo = DeviceInfo("test", "test")
                    }
                val api = sdk.createApi(baseUrl = owner.serverUrl, accessToken = owner.token)
                val client = mockk<JellyfinClient> { coEvery { api(owner.serverUrl, owner.token) } returns api }
                val repository = MusicBrowseRepository(client, sessions, Dispatchers.IO)
                val artists = repository.page(libraryId, null, "Artist", 0, 40) as AppResult.Success
                assertEquals(
                    artistId,
                    artists.data.items
                        .single()
                        .id,
                )
                repository.page(libraryId, artistId, "Album", 40, 40)
                val first = server.takeRequest()
                val albums = server.takeRequest()
                assertTrue(first.path.orEmpty().contains("/Artists/AlbumArtists"))
                assertEquals(libraryId.replace("-", ""), parameter(first, "ParentId")?.replace("-", ""))
                assertEquals(libraryId.replace("-", ""), parameter(albums, "ParentId")?.replace("-", ""))
                assertEquals(artistId.replace("-", ""), parameter(albums, "AlbumArtistIds")?.replace("-", ""))
                assertEquals("MusicAlbum", parameter(albums, "IncludeItemTypes"))
                assertEquals("40", parameter(albums, "StartIndex"))
            } finally {
                server.shutdown()
            }
        }

    private fun parameter(
        request: RecordedRequest,
        name: String,
    ): String? {
        val url = requireNotNull(request.requestUrl)
        val key = url.queryParameterNames.firstOrNull { it.equals(name, ignoreCase = true) } ?: return null
        return url.queryParameter(key)
    }
}
