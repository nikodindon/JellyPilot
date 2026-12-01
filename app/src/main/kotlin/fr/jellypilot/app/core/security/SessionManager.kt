package fr.jellypilot.app.core.security

import android.os.Build
import fr.jellypilot.app.core.datastore.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Active authenticated session. The token itself is never logged nor persisted in plain text. */
data class Session(
    val serverUrl: String,
    val serverName: String,
    val serverVersion: String,
    val userId: String,
    val userName: String,
    val deviceId: String,
    val token: String,
) {
    val deviceName: String get() = Build.MODEL ?: "Android"
}

@Singleton
class SessionManager
    @Inject
    constructor(
        private val settings: SettingsDataStore,
        private val tokenStore: TokenStore,
        private val savedSessions: SavedSessionStore,
    ) {
        private val mutex = Mutex()
        private val _session = MutableStateFlow<Session?>(null)
        val session: StateFlow<Session?> = _session.asStateFlow()

        /** Rebuild the in-memory session from DataStore + the Keystore-encrypted token. */
        suspend fun restore() =
            mutex.withLock {
                val prefs = settings.current()
                val token = tokenStore.readToken()
                val deviceId = settings.getOrCreateDeviceId()
                _session.value =
                    if (
                        prefs.serverUrl != null &&
                        prefs.userId != null &&
                        token != null
                    ) {
                        Session(
                            serverUrl = prefs.serverUrl,
                            serverName = prefs.serverName.orEmpty(),
                            serverVersion = prefs.serverVersion.orEmpty(),
                            userId = prefs.userId,
                            userName = prefs.userName.orEmpty(),
                            deviceId = deviceId,
                            token = token,
                        )
                    } else {
                        null
                    }
            }

        suspend fun save(session: Session) =
            mutex.withLock {
                savedSessions.save(session)
                settings.setServer(session.serverUrl, session.serverName, session.serverVersion)
                settings.setUser(session.userId, session.userName)
                tokenStore.saveToken(session.token)
                settings.rememberServer(
                    fr.jellypilot.app.core.datastore.SavedServer(
                        session.serverUrl,
                        session.serverName,
                        session.userName,
                    ),
                )
                _session.value = session
            }

        suspend fun clear() =
            mutex.withLock {
                _session.value?.let {
                    savedSessions.forget(
                        fr.jellypilot.app.core.datastore
                            .SavedServer(it.serverUrl, it.serverName, it.userName),
                    )
                }
                tokenStore.clear()
                settings.clearSession()
                _session.value = null
            }

        /** Current session or null; used by the image loader / auth interceptor. */
        fun current(): Session? = _session.value

        fun require(): Session = requireNotNull(current()) { "No active session" }
    }
