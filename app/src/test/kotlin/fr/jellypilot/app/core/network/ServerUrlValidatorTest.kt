package fr.jellypilot.app.core.network

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ServerUrlValidatorTest {
    @Test
    fun `adds the default Jellyfin port to a bare LAN address`() {
        val result = ServerUrlValidator.validate("192.168.1.20")

        val address = (result as AppResult.Success).data
        assertEquals("http://192.168.1.20:8096", address.url)
        assertTrue(address.isCleartext)
    }

    @Test
    fun `keeps an explicit port and removes a trailing slash`() {
        val address = (ServerUrlValidator.validate("http://jellyfin.local:8097/") as AppResult.Success).data

        assertEquals("http://jellyfin.local:8097", address.url)
    }

    @Test
    fun `accepts a private HTTPS URL without warning`() {
        val address = (ServerUrlValidator.validate("https://media.example.com/jellyfin") as AppResult.Success).data

        assertEquals("https://media.example.com/jellyfin", address.url)
        assertFalse(address.isCleartext)
    }

    @Test
    fun `rejects plain HTTP on a public host`() {
        val result = ServerUrlValidator.validate("http://media.example.com")

        assertEquals(AppError.NotPrivateAddress, (result as AppResult.Failure).error)
    }

    @Test
    fun `accepts loopback, CGNAT, local and tailscale hosts over HTTP`() {
        listOf(
            "http://127.0.0.1:8096",
            "http://10.1.2.3:8096",
            "http://100.100.1.2:8096",
            "http://jellyfin.local:8096",
            "http://jellyfin.ts.net",
        ).forEach { input ->
            assertTrue(ServerUrlValidator.validate(input) is AppResult.Success, input)
        }
    }

    @Test
    fun `rejects malformed input and unknown schemes`() {
        listOf("", "ftp://jellyfin.local", "http://", "http://host:not-a-port")
            .forEach { input ->
                assertTrue(ServerUrlValidator.validate(input) is AppResult.Failure, input)
            }
    }
}
