package fr.jellypilot.app.core.security

import fr.jellypilot.app.core.datastore.SavedServer
import org.json.JSONObject
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/** Complete account records are encrypted; passwords are never retained. */
@Singleton
class SavedSessionStore
    @Inject
    constructor(
        private val tokens: TokenStore,
    ) {
        fun save(session: Session) {
            val record =
                JSONObject()
                    .put("url", session.serverUrl)
                    .put("name", session.serverName)
                    .put("version", session.serverVersion)
                    .put("userId", session.userId)
                    .put("userName", session.userName)
                    .put("deviceId", session.deviceId)
                    .put("token", session.token)
            tokens.saveToken(record.toString(), key(session.serverUrl, session.userName))
        }

        fun read(server: SavedServer): Session? =
            runCatching {
                val record = tokens.readToken(key(server.url, server.username)) ?: return null
                val json = JSONObject(record)
                if (json.getString("url") != server.url || json.getString("userName") != server.username) return null
                Session(
                    json.getString("url"),
                    json.getString("name"),
                    json.getString("version"),
                    json.getString("userId"),
                    json.getString("userName"),
                    json.getString("deviceId"),
                    json.getString("token"),
                )
            }.getOrNull()

        fun forget(server: SavedServer) {
            tokens.remove(key(server.url, server.username))
        }

        private fun key(
            url: String,
            username: String,
        ): String {
            val identity = JSONObject().put("url", url).put("username", username).toString()
            return "account_" +
                MessageDigest
                    .getInstance("SHA-256")
                    .digest(identity.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) }
        }
    }
