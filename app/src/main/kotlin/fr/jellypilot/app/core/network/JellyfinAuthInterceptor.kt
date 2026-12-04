package fr.jellypilot.app.core.network

import fr.jellypilot.app.core.datastore.SavedServer
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import javax.inject.Inject
import javax.inject.Singleton

/** Public scope markers are stripped; a token is resolved only on the network thread. */
@Singleton
class JellyfinAuthInterceptor
    @Inject
    constructor(
        private val sessions: SessionManager,
        private val vault: SavedSessionStore,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            val scoped = IMAGE_SCOPE_HEADERS.any { request.header(it) != null }
            val owner =
                if (scoped) {
                    scopedSession(request)
                } else {
                    sessions.current()?.takeIf {
                        ImageUrls.belongsToServer(request.url.toString(), it.serverUrl)
                    }
                }
            if (scoped && owner == null) throw IOException("Image account is unavailable")
            val clean = request.newBuilder().removeHeader("Authorization")
            IMAGE_SCOPE_HEADERS.forEach(clean::removeHeader)
            owner?.let { clean.header("Authorization", ImageUrls.authHeader(it.token, it.deviceId, it.deviceName)) }
            return chain.proceed(clean.build())
        }

        private fun scopedSession(request: Request): Session? {
            val server = decode(request.header(IMAGE_SERVER)) ?: return null
            val user = decode(request.header(IMAGE_USER)) ?: return null
            val username = decode(request.header(IMAGE_USERNAME)) ?: return null
            if (!ImageUrls.belongsToServer(request.url.toString(), server)) return null
            val active = sessions.current()?.takeIf { it.serverUrl == server && it.userId == user }
            return active ?: vault.read(SavedServer(server, "", username))?.takeIf { it.userId == user }
        }

        private fun decode(value: String?): String? =
            value?.let {
                runCatching { URLDecoder.decode(it, StandardCharsets.UTF_8.name()) }.getOrNull()
            }
    }

internal const val IMAGE_SERVER = "X-JellyPilot-Image-Server"
internal const val IMAGE_USER = "X-JellyPilot-Image-User"
internal const val IMAGE_USERNAME = "X-JellyPilot-Image-Username"
internal val IMAGE_SCOPE_HEADERS = listOf(IMAGE_SERVER, IMAGE_USER, IMAGE_USERNAME)
