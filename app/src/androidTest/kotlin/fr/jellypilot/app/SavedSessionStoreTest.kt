package fr.jellypilot.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.jellypilot.app.core.datastore.SavedServer
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SavedSessionStoreTest {
    @Test
    fun accountsAreEncryptedAndIsolatedByServerAndUser() {
        // Test-package preferences: never read or replace the personal app's credentials.
        val context = InstrumentationRegistry.getInstrumentation().context
        val vault = SavedSessionStore(TokenStore(context))
        val first =
            Session("https://one.example", "One", "10.11.11", "user-one", "alice", "test-device", "test-token-one")
        val second = first.copy(serverUrl = "https://two.example", token = "test-token-two")
        val third = first.copy(userId = "user-two", userName = "bob", token = "test-token-three")
        val accounts = listOf(first, second, third)

        fun server(session: Session) = SavedServer(session.serverUrl, session.serverName, session.userName)
        try {
            accounts.forEach(vault::save)
            accounts.forEach { assertEquals(it, vault.read(server(it))) }
            val stored =
                context
                    .getSharedPreferences("jellypilot_secure_tokens", 0)
                    .all.values
                    .joinToString()
            accounts.forEach { assertFalse(stored.contains(it.token)) }
            assertFalse(stored.contains("https://one.example"))
            vault.forget(server(first))
            assertNull(vault.read(server(first)))
            assertEquals(second, vault.read(server(second)))
            assertEquals(third, vault.read(server(third)))
        } finally {
            accounts.forEach { vault.forget(server(it)) }
        }
    }
}
