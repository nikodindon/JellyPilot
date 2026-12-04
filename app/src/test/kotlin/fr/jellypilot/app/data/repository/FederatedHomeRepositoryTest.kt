package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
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
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.concurrent.CopyOnWriteArrayList

class FederatedHomeRepositoryTest {
    private val id = "00000000-0000-0000-0000-000000000001"
    private val user = "00000000-0000-0000-0000-000000000002"

    @Test
    fun `library views use isolated source credentials without activating accounts`() =
        runBlocking {
            val firstHeaders = CopyOnWriteArrayList<String>()
            val otherHeaders = CopyOnWriteArrayList<String>()
            val first = server("First library", firstHeaders)
            val other = server("Other library", otherHeaders)
            try {
                val active = session(first, "fake-first-token")
                val remote = session(other, "fake-other-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val vault = mockk<SavedSessionStore> { every { read(any()) } returns remote }
                val repository = repository(active, remote, sessions, vault)
                val one = repository.libraries(account(active)) as AppResult.Success
                val two = repository.libraries(account(remote)) as AppResult.Success
                assertEquals("First library", one.data.single().name)
                assertEquals("Other library", two.data.single().name)
                assertTrue(firstHeaders.single().contains(active.token))
                assertTrue(otherHeaders.single().contains(remote.token))
                assertTrue(!otherHeaders.single().contains(active.token))
                assertTrue(
                    first
                        .takeRequest()
                        .path
                        .orEmpty()
                        .contains("Views"),
                )
                coVerify(exactly = 0) { sessions.save(any()) }
            } finally {
                first.shutdown()
                other.shutdown()
            }
        }

    @Test
    fun `refused library views report unauthorized`() =
        runBlocking {
            val server = server("Denied", CopyOnWriteArrayList(), deny = true)
            try {
                val active = session(server, "fake-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val result =
                    repository(
                        active,
                        active,
                        sessions,
                        mockk(),
                    ).libraries(account(active)) as AppResult.Failure
                assertEquals(AppError.Unauthorized, result.error)
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `home rows use only the correct source credentials without activating either account`() =
        runBlocking {
            val firstHeaders = CopyOnWriteArrayList<String>()
            val secondHeaders = CopyOnWriteArrayList<String>()
            val first = server("First", firstHeaders)
            val second = server("Second", secondHeaders)
            try {
                val active = session(first, "fake-first-token")
                val remote = session(second, "fake-second-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val vault = mockk<SavedSessionStore> { every { read(any()) } returns remote }
                val repository = repository(active, remote, sessions, vault)
                val one = repository.home(account(active)) as AppResult.Success
                val two = repository.home(account(remote)) as AppResult.Success
                assertEquals(
                    "First",
                    one.data.data.resume
                        .single()
                        .name,
                )
                assertEquals(
                    "Second",
                    two.data.data.latest
                        .single()
                        .name,
                )
                assertEquals(3, firstHeaders.size)
                assertEquals(3, secondHeaders.size)
                assertTrue(firstHeaders.all { it.contains(active.token) && !it.contains(remote.token) })
                assertTrue(secondHeaders.all { it.contains(remote.token) && !it.contains(active.token) })
                coVerify(exactly = 0) { sessions.save(any()) }
            } finally {
                first.shutdown()
                second.shutdown()
            }
        }

    @Test
    fun `a failing row preserves the other rows and marks the payload partial`() =
        runBlocking {
            val server = server("Available", CopyOnWriteArrayList(), failNext = true)
            try {
                val active = session(server, "fake-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val result = repository(active, active, sessions, mockk()).home(account(active)) as AppResult.Success
                assertTrue(result.data.partial)
                assertEquals(1, result.data.data.resume.size)
                assertEquals(1, result.data.data.latest.size)
                assertTrue(
                    result.data.data.nextUp
                        .isEmpty(),
                )
            } finally {
                server.shutdown()
            }
        }

    @Test
    fun `an entirely refused source reports access failure rather than an empty account`() =
        runBlocking {
            val server = server("Denied", CopyOnWriteArrayList(), deny = true)
            try {
                val active = session(server, "fake-token")
                val sessions = mockk<SessionManager> { every { current() } returns active }
                val result = repository(active, active, sessions, mockk()).home(account(active)) as AppResult.Failure
                assertEquals(AppError.Unauthorized, result.error)
            } finally {
                server.shutdown()
            }
        }

    private fun repository(
        active: Session,
        remote: Session,
        sessions: SessionManager,
        vault: SavedSessionStore,
    ): FederatedCatalogRepository {
        val sdk =
            createJellyfin {
                context = mockk(relaxed = true)
                clientInfo = ClientInfo("JellyPilotTest", "1")
                deviceInfo =
                    DeviceInfo("test", "test")
            }
        val client =
            mockk<JellyfinClient> {
                coEvery { api(active.serverUrl, active.token) } returns
                    sdk.createApi(baseUrl = active.serverUrl, accessToken = active.token)
                coEvery { api(remote.serverUrl, remote.token) } returns
                    sdk.createApi(baseUrl = remote.serverUrl, accessToken = remote.token)
            }
        return FederatedCatalogRepository(client, sessions, vault, mockk(), mockk(relaxed = true), Dispatchers.IO)
    }

    private fun session(
        server: MockWebServer,
        token: String,
    ) = Session(server.url("/").toString().trimEnd('/'), "Server", "10.11.11", user, "User", "test", token)

    private fun account(session: Session) =
        SearchAccount(session.serverUrl, session.userId, session.serverName, session.userName)

    private fun server(
        title: String,
        headers: MutableList<String>,
        failNext: Boolean = false,
        deny: Boolean = false,
    ): MockWebServer =
        MockWebServer().apply {
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse {
                        headers.add(request.headers.joinToString { it.second })
                        if (deny) return MockResponse().setResponseCode(401).setBody("{}")
                        if (failNext &&
                            request.path.orEmpty().contains("NextUp")
                        ) {
                            return MockResponse().setResponseCode(500).setBody("{}")
                        }
                        val item = """{"Id":"$id","Name":"$title","Type":"Movie"}"""
                        val body =
                            if (request.path.orEmpty().contains(
                                    "Latest",
                                )
                            ) {
                                "[$item]"
                            } else {
                                """{"Items":[$item],"TotalRecordCount":1,"StartIndex":0}"""
                            }
                        return MockResponse().setHeader("Content-Type", "application/json").setBody(body)
                    }
                }
            start()
        }
}
