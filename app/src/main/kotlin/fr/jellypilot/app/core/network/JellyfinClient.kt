package fr.jellypilot.app.core.network

import android.content.Context
import android.os.Build
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.BuildConfig
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.domain.model.ServerInfo
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jellyfin.sdk.Jellyfin
import org.jellyfin.sdk.api.client.ApiClient
import org.jellyfin.sdk.api.client.exception.InvalidStatusException
import org.jellyfin.sdk.api.client.extensions.systemApi
import org.jellyfin.sdk.createJellyfin
import org.jellyfin.sdk.model.ClientInfo
import org.jellyfin.sdk.model.DeviceInfo
import java.io.IOException
import java.net.UnknownHostException
import javax.inject.Inject
import javax.inject.Singleton
import javax.net.ssl.SSLException

@PublishedApi
internal const val HTTP_UNAUTHORIZED = 401

@PublishedApi
internal const val HTTP_FORBIDDEN = 403

@PublishedApi
internal const val HTTP_NOT_FOUND = 404

@Singleton
class JellyfinClient
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
        private val settings: SettingsDataStore,
    ) {
        private val mutex = Mutex()
        private var jellyfin: Jellyfin? = null
        private var cachedApi: ApiClient? = null
        private var cachedKey: String? = null

        /** Returns an API client for [serverUrl] (and optional access token), reusing the OkHttp pool. */
        suspend fun api(
            serverUrl: String,
            accessToken: String? = null,
        ): ApiClient =
            mutex.withLock {
                val sdk = jellyfin ?: buildSdk().also { jellyfin = it }
                val key = "$serverUrl|$accessToken"
                cachedApi?.let { if (cachedKey == key) return it }
                return sdk.createApi(baseUrl = serverUrl, accessToken = accessToken).also {
                    cachedApi = it
                    cachedKey = key
                }
            }

        /** Drops the cached client after sign-out or server change. */
        fun invalidate() {
            cachedApi = null
            cachedKey = null
        }

        suspend fun publicInfo(serverUrl: String): AppResult<ServerInfo> =
            runCatchingApi {
                val response = api(serverUrl).systemApi.getPublicSystemInfo()
                val info = response.content
                val version = info.version ?: return@runCatchingApi AppResult.Failure(AppError.NotJellyfin)
                if (info.serverName.isNullOrBlank()) return@runCatchingApi AppResult.Failure(AppError.NotJellyfin)
                if (!isVersionSupported(version)) return@runCatchingApi AppResult.Failure(AppError.ServerTooOld)
                AppResult.Success(
                    ServerInfo(
                        name = info.serverName.orEmpty(),
                        version = version,
                        id = info.id?.toString(),
                    ),
                )
            }

        private suspend fun buildSdk(): Jellyfin =
            createJellyfin {
                context = this@JellyfinClient.context
                clientInfo = ClientInfo(name = CLIENT_NAME, version = BuildConfig.VERSION_NAME)
                deviceInfo =
                    DeviceInfo(
                        id = settings.getOrCreateDeviceId(),
                        name = Build.MODEL ?: "Android device",
                    )
            }

        companion object {
            const val CLIENT_NAME = "JellyPilot"
            private const val MIN_MAJOR = 10
            private const val MIN_MINOR = 11

            fun isVersionSupported(version: String): Boolean {
                val parts = version.substringBefore('-').split('.')
                val major = parts.getOrNull(0)?.toIntOrNull() ?: return true
                val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
                return major > MIN_MAJOR || (major == MIN_MAJOR && minor >= MIN_MINOR)
            }
        }
    }

/** Maps Jellyfin/OkHttp exceptions to user-facing error categories. */
@Suppress("TooGenericExceptionCaught")
inline fun <T> runCatchingApi(block: () -> AppResult<T>): AppResult<T> =
    try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: org.jellyfin.sdk.api.client.exception.TimeoutException) {
        AppResult.Failure(AppError.Network, e)
    } catch (e: InvalidStatusException) {
        when (e.status) {
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> AppResult.Failure(AppError.Unauthorized, e)
            HTTP_NOT_FOUND -> AppResult.Failure(AppError.NotFound, e)
            else -> AppResult.Failure(AppError.Unknown, e)
        }
    } catch (e: SSLException) {
        AppResult.Failure(AppError.Tls, e)
    } catch (e: UnknownHostException) {
        AppResult.Failure(AppError.Network, e)
    } catch (e: IOException) {
        AppResult.Failure(AppError.Network, e)
    } catch (e: Exception) {
        if (BuildConfig.DEBUG) Log.w("JellyPilotApi", "Jellyfin API call failed", e)
        AppResult.Failure(AppError.Unknown, e)
    }
