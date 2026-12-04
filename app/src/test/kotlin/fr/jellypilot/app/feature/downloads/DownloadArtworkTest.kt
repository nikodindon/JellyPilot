package fr.jellypilot.app.feature.downloads

import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class DownloadArtworkTest {
    @TempDir lateinit var directory: File
    private val id = "00000000-0000-0000-0000-000000000001"

    @Test
    fun `missing artwork URLs use the owning album image without fetching the catalogue or media`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setBody("image"))
                val owner = owner(server)
                val original = entry(owner)
                val legacy = original.copy(item = original.item.copy(posterUrl = null, albumId = "album-id"))
                assertTrue(artwork().fetch(directory, legacy, owner) { true })
                val request = server.takeRequest()
                assertTrue(request.path.orEmpty().startsWith("/jellyfin/Items/album-id/Images/Primary?"))
                assertEquals(1, server.requestCount)
            }
        }

    private fun owner(server: MockWebServer) =
        Session(server.url("/jellyfin").toString(), "Server", "10.11.11", "user", "User", "device", "fake-token")

    private fun entry(
        owner: Session,
        image: String = "${owner.serverUrl}/Items/album/Images/Primary",
    ) = OfflineDownload(
        id,
        owner.serverUrl,
        owner.userId,
        owner.userName,
        owner.serverName,
        MediaItem("track", "Track", MediaKind.Audio, posterUrl = image),
        status = DownloadStatus.Ready,
    )

    private fun artwork() = DownloadArtwork(validate = { it.readText() == "image" })

    @Test
    fun `artwork is authenticated bounded and atomically stored without touching the media`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setBody("image"))
                val owner = owner(server)
                val media = File(directory, "$id.media").apply { writeText("original-media") }
                assertTrue(artwork().fetch(directory, entry(owner), owner) { true })
                val request = server.takeRequest()
                assertEquals("512", request.requestUrl?.queryParameter("maxWidth"))
                assertEquals("Jpg", request.requestUrl?.queryParameter("format"))
                assertTrue(request.getHeader("Authorization").orEmpty().contains(owner.token))
                assertFalse(request.path.orEmpty().contains(owner.token))
                assertEquals("image", artworkFiles(directory, id).first().readText())
                assertTrue(artworkFiles(directory, id).drop(1).none { it.exists() })
                assertEquals("original-media", media.readText())
            }
        }

    @Test
    fun `cross account and external artwork never receive a request`() =
        runBlocking {
            MockWebServer().use { server ->
                val owner = owner(server)
                assertFalse(artwork().fetch(directory, entry(owner), owner.copy(userId = "other")) { true })
                assertFalse(artwork().fetch(directory, entry(owner, "https://elsewhere.example/image"), owner) { true })
                assertFalse(artwork().fetch(directory, entry(owner), owner) { false })
                assertEquals(0, server.requestCount)
            }
        }

    @Test
    fun `redirects are not followed and partial files are removed`() =
        runBlocking {
            MockWebServer().use { server ->
                MockWebServer().use { other ->
                    server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", other.url("/image")))
                    val owner = owner(server)
                    assertFalse(artwork().fetch(directory, entry(owner), owner) { true })
                    assertEquals(0, other.requestCount)
                    assertTrue(artworkFiles(directory, id).none { it.exists() })
                }
            }
        }

    @Test
    fun `oversized known and chunked images are rejected`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setBody("x".repeat(MAX_ARTWORK_BYTES.toInt() + 1)))
                server.enqueue(MockResponse().setChunkedBody("x".repeat(MAX_ARTWORK_BYTES.toInt() + 1), 64 * 1024))
                val owner = owner(server)
                repeat(2) {
                    assertFalse(artwork().fetch(directory, entry(owner), owner) { true })
                    assertTrue(artworkFiles(directory, id).none { it.exists() })
                }
            }
        }

    @Test
    fun `missing corrupt and undecodable images remain optional`() =
        runBlocking {
            MockWebServer().use { server ->
                server.enqueue(MockResponse().setResponseCode(404))
                server.enqueue(MockResponse().setBody("not-an-image"))
                val owner = owner(server)
                repeat(2) {
                    assertFalse(artwork().fetch(directory, entry(owner), owner) { true })
                    assertTrue(artworkFiles(directory, id).none { it.exists() })
                }
            }
        }

    @Test
    fun `existing artwork does not require the server and still enforces the owner`() =
        runBlocking {
            MockWebServer().use { server ->
                val owner = owner(server)
                artworkFiles(directory, id).first().writeText("image")
                assertTrue(artwork().fetch(directory, entry(owner), owner) { true })
                assertFalse(artwork().fetch(directory, entry(owner), owner.copy(userId = "other")) { true })
                assertEquals(0, server.requestCount)
            }
        }

    @Test
    fun `old indexes migrate without local paths or tokens in artwork metadata`() {
        MockWebServer().use { server ->
            val original = entry(owner(server))
            val encoded = Json.encodeToString(original)
            assertFalse(encoded.contains("artworkStatus"))
            val decoded = Json.decodeFromString<OfflineDownload>(encoded)
            assertEquals(ArtworkStatus.Missing, decoded.artworkStatus)
            val updated =
                Json.encodeToString(
                    decoded.copy(artworkStatus = ArtworkStatus.Ready, localArtworkUri = "file:///private/artwork"),
                )
            assertTrue(updated.contains("Ready"))
            assertFalse(updated.contains("file:///"))
            assertFalse(updated.contains("fake-token"))
        }
    }
}
