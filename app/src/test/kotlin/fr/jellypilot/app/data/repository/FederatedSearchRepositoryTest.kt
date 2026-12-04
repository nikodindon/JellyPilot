package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.SearchAccount
import io.mockk.coEvery
import io.mockk.coVerify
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
import java.util.concurrent.CopyOnWriteArrayList

class FederatedSearchRepositoryTest {
    private val itemId = "00000000-0000-0000-0000-000000000001"
    private val userId = "00000000-0000-0000-0000-000000000002"

    @Test
    fun `denied account verification cannot switch sessions or stop existing playback`() =
        runBlocking {
            val server = MockWebServer()
            server.enqueue(MockResponse().setResponseCode(401).setBody("{}"))
            server.start()
            try {
                val remote = session(server, "fake-remote-token")
                val active = remote.copy(serverUrl = "https://active.example", token = "fake-active-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val vault = mockk<SavedSessionStore> { every { read(any()) } returns remote }
                val context = mockk<android.content.Context>(relaxed = true)
                val sdk =
                    createJellyfin {
                        this.context = context
                        clientInfo = ClientInfo("JellyPilotTest", "1")
                        deviceInfo = DeviceInfo("test", "test")
                    }
                val client =
                    mockk<JellyfinClient> {
                        coEvery { api(remote.serverUrl, remote.token) } returns
                            sdk.createApi(baseUrl = remote.serverUrl, accessToken = remote.token)
                    }
                val repository = FederatedCatalogRepository(client, sessions, vault, mockk(), context, Dispatchers.IO)
                val result = repository.activate(SearchAccount(remote.serverUrl, userId, "Remote", "User"))
                assertEquals(fr.jellypilot.app.core.common.AppError.Unauthorized, (result as AppResult.Failure).error)
                coVerify(exactly = 0) { sessions.save(any()) }
                io.mockk.verify(exactly = 0) { context.stopService(any()) }
                assertEquals(active, sessions.current())
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `requests use only their origin credentials and do not change the active account`() =
        runBlocking {
            val firstRequests = CopyOnWriteArrayList<String>()
            val secondRequests = CopyOnWriteArrayList<String>()
            val first = server("First")
            val second = server("Second")
            try {
                val active = session(first, "fake-first-token")
                val remote = session(second, "fake-second-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val vault =
                    mockk<SavedSessionStore> {
                        every { read(any()) } returns remote
                    }
                val sdk =
                    createJellyfin {
                        context = mockk(relaxed = true)
                        clientInfo = ClientInfo("JellyPilotTest", "1")
                        deviceInfo = DeviceInfo("test", "test")
                    }
                val client =
                    mockk<JellyfinClient> {
                        coEvery { api(active.serverUrl, active.token) } returns
                            sdk.createApi(baseUrl = active.serverUrl, accessToken = active.token)
                        coEvery { api(remote.serverUrl, remote.token) } returns
                            sdk.createApi(baseUrl = remote.serverUrl, accessToken = remote.token)
                    }
                val repository =
                    FederatedCatalogRepository(
                        client,
                        sessions,
                        vault,
                        mockk<SettingsDataStore>(),
                        mockk(),
                        Dispatchers.IO,
                    )
                val a = SearchAccount(active.serverUrl, userId, "First", "User")
                val b = SearchAccount(remote.serverUrl, userId, "Second", "User")
                val firstPage = repository.search(a, "film", null, 0, 40) as AppResult.Success
                val secondPage = repository.search(b, "film", null, 40, 40) as AppResult.Success
                val firstRequest = first.takeRequest()
                val secondRequest = second.takeRequest()
                firstRequests.add(firstRequest.requestUrl.toString() + firstRequest.headers.joinToString { it.second })
                secondRequests.add(
                    secondRequest.requestUrl.toString() + secondRequest.headers.joinToString { it.second },
                )
                assertEquals(
                    "First",
                    firstPage.data.items
                        .single()
                        .name,
                )
                assertEquals(
                    "Second",
                    secondPage.data.items
                        .single()
                        .name,
                )
                assertEquals(
                    itemId,
                    secondPage.data.items
                        .single()
                        .id,
                )
                assertTrue(firstRequests.single().contains(active.token))
                assertFalse(firstRequests.single().contains(remote.token))
                assertTrue(secondRequests.single().contains(remote.token))
                assertFalse(secondRequests.single().contains(active.token))
                assertTrue(secondRequests.single().contains("startIndex=40", ignoreCase = true))
                coVerify(exactly = 0) { sessions.save(any()) }
                coVerify(exactly = 1) { client.api(remote.serverUrl, remote.token) }
            } finally {
                first.shutdown()
                second.shutdown()
            }
        }

    private fun session(
        server: MockWebServer,
        token: String,
    ) = Session(server.url("/").toString().trimEnd('/'), "Test", "10.11.11", userId, "User", "test", token)

    private fun server(title: String): MockWebServer =
        MockWebServer().apply {
            val json =
                """
                {"Items":[{"Id":"$itemId","Name":"$title","Type":"Movie"}],
                "TotalRecordCount":80,"StartIndex":0}
                """.trimIndent()
            enqueue(MockResponse().setHeader("Content-Type", "application/json").setBody(json))
            start()
        }
}
