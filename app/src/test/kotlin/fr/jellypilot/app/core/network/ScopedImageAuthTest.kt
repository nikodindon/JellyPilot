package fr.jellypilot.app.core.network

import fr.jellypilot.app.core.datastore.SavedServer
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import io.mockk.every
import io.mockk.mockk
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

class ScopedImageAuthTest {
    private fun encode(value: String) = URLEncoder.encode(value, StandardCharsets.UTF_8.name())

    private fun owner(server: MockWebServer) =
        Session(server.url("/jellyfin").toString(), "Server", "10.11.11", "alice", "Alice", "test", "fake-alice-token")

    private fun request(
        url: String,
        account: Session,
    ): Request =
        Request
            .Builder()
            .url(url)
            .header(IMAGE_SERVER, encode(account.serverUrl))
            .header(IMAGE_USER, encode(account.userId))
            .header(IMAGE_USERNAME, encode(account.userName))
            .build()

    @Test
    fun `same host different accounts use their own token and scope markers never leave the app`() {
        val server = MockWebServer()
        server.enqueue(MockResponse().setBody("image"))
        server.start()
        try {
            val active = owner(server)
            val remote = active.copy(userId = "elise", userName = "Élise", token = "fake-elise-token")
            val sessions = mockk<SessionManager> { every { current() } returns active }
            val vault =
                mockk<SavedSessionStore> {
                    every { read(SavedServer(remote.serverUrl, "", remote.userName)) } returns
                        remote
                }
            val client = scopedImageClient(OkHttpClient(), JellyfinAuthInterceptor(sessions, vault))
            client
                .newCall(
                    request(server.url("/jellyfin/Items/id/Images/Primary").toString(), remote),
                ).execute()
                .close()
            val received = server.takeRequest()
            assertTrue(received.getHeader("Authorization").orEmpty().contains(remote.token))
            assertFalse(received.getHeader("Authorization").orEmpty().contains(active.token))
            IMAGE_SCOPE_HEADERS.forEach { assertNull(received.getHeader(it)) }
            assertFalse(received.requestUrl.toString().contains(remote.token))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `expired image scope cannot fall back to the active account`() {
        val server = MockWebServer()
        server.start()
        try {
            val active = owner(server)
            val sessions = mockk<SessionManager> { every { current() } returns active }
            val vault = mockk<SavedSessionStore> { every { read(any()) } returns null }
            val client = scopedImageClient(OkHttpClient(), JellyfinAuthInterceptor(sessions, vault))
            var rejected = false
            try {
                client
                    .newCall(
                        request(
                            server.url("/jellyfin/Items/id/Images/Primary").toString(),
                            active.copy(userId = "missing"),
                        ),
                    ).execute()
                    .close()
            } catch (
                _: IOException,
            ) {
                rejected = true
            }
            assertTrue(rejected)
            assertNull(server.takeRequest(100, TimeUnit.MILLISECONDS))
        } finally {
            server.shutdown()
        }
    }

    @Test
    fun `sibling server paths and schemes are not trusted as the same origin`() {
        assertTrue(
            ImageUrls.belongsToServer(
                "https://example.com/jellyfin/Items/id/Images/Primary",
                "https://example.com/jellyfin",
            ),
        )
        assertFalse(
            ImageUrls.belongsToServer("https://example.com/jellyfin-other/Items/id", "https://example.com/jellyfin"),
        )
        assertFalse(ImageUrls.belongsToServer("http://example.com/jellyfin/Items/id", "https://example.com/jellyfin"))
    }

    @Test
    fun `authenticated images do not follow redirects to other servers`() {
        val server = MockWebServer()
        val other = MockWebServer()
        other.start()
        server.enqueue(MockResponse().setResponseCode(302).setHeader("Location", other.url("/image")))
        server.start()
        try {
            val active = owner(server)
            val sessions = mockk<SessionManager> { every { current() } returns active }
            val client = scopedImageClient(OkHttpClient(), JellyfinAuthInterceptor(sessions, mockk()))
            client
                .newCall(
                    Request.Builder().url(server.url("/jellyfin/Items/id/Images/Primary")).build(),
                ).execute()
                .close()
            assertTrue(
                server
                    .takeRequest()
                    .getHeader("Authorization")
                    .orEmpty()
                    .contains(active.token),
            )
            assertNull(other.takeRequest(100, TimeUnit.MILLISECONDS))
        } finally {
            server.shutdown()
            other.shutdown()
        }
    }
}
