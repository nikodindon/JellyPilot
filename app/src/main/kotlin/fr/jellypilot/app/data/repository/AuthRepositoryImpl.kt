package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.ServerAddress
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toAuthUser
import fr.jellypilot.app.domain.model.AuthUser
import fr.jellypilot.app.domain.model.QuickConnectSession
import fr.jellypilot.app.domain.model.ServerInfo
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import org.jellyfin.sdk.api.client.extensions.authenticateUserByName
import org.jellyfin.sdk.api.client.extensions.authenticateWithQuickConnect
import org.jellyfin.sdk.api.client.extensions.quickConnectApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.model.api.AuthenticationResult
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AuthRepositoryImpl
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessionManager: SessionManager,
        private val settings: SettingsDataStore,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) : AuthRepository {
        override suspend fun validateServer(address: ServerAddress): AppResult<ServerInfo> =
            withContext(io) { client.publicInfo(address.url) }

        override suspend fun publicUsers(serverUrl: String): AppResult<List<AuthUser>> =
            withContext(io) {
                runCatchingApi {
                    val users =
                        client
                            .api(serverUrl)
                            .userApi
                            .getPublicUsers()
                            .content
                    AppResult.Success(users.map { it.toAuthUser(serverUrl) })
                }
            }

        override suspend fun signIn(
            serverUrl: String,
            serverInfo: ServerInfo,
            username: String,
            password: String,
        ): AppResult<Session> =
            withContext(io) {
                runCatchingApi {
                    val result =
                        client
                            .api(serverUrl)
                            .userApi
                            .authenticateUserByName(username = username, password = password)
                            .content
                    completeSignIn(serverUrl, serverInfo, result)
                }
            }

        override suspend fun quickConnectEnabled(serverUrl: String): Boolean =
            withContext(io) {
                runCatching {
                    client
                        .api(serverUrl)
                        .quickConnectApi
                        .getQuickConnectEnabled()
                        .content
                }.getOrDefault(false)
            }

        override suspend fun quickConnectStart(serverUrl: String): AppResult<QuickConnectSession> =
            withContext(io) {
                runCatchingApi {
                    val result =
                        client
                            .api(serverUrl)
                            .quickConnectApi
                            .initiateQuickConnect()
                            .content
                    AppResult.Success(QuickConnectSession(code = result.code, secret = result.secret))
                }
            }

        override suspend fun quickConnectPoll(
            serverUrl: String,
            secret: String,
        ): AppResult<Boolean> =
            withContext(io) {
                runCatchingApi {
                    val result =
                        client
                            .api(serverUrl)
                            .quickConnectApi
                            .getQuickConnectState(secret)
                            .content
                    AppResult.Success(result.authenticated)
                }
            }

        override suspend fun signInQuickConnect(
            serverUrl: String,
            serverInfo: ServerInfo,
            secret: String,
        ): AppResult<Session> =
            withContext(io) {
                runCatchingApi {
                    val result =
                        client
                            .api(serverUrl)
                            .userApi
                            .authenticateWithQuickConnect(secret)
                            .content
                    completeSignIn(serverUrl, serverInfo, result)
                }
            }

        override suspend fun signOut() {
            sessionManager.clear()
            client.invalidate()
        }

        private suspend fun completeSignIn(
            serverUrl: String,
            serverInfo: ServerInfo,
            result: AuthenticationResult,
        ): AppResult<Session> {
            val token = result.accessToken ?: return AppResult.Failure(AppError.Unauthorized)
            val user = result.user ?: return AppResult.Failure(AppError.Unauthorized)
            val session =
                Session(
                    serverUrl = serverUrl,
                    serverName = serverInfo.name,
                    serverVersion = serverInfo.version,
                    userId = user.id.toString(),
                    userName = user.name.orEmpty(),
                    deviceId = settings.getOrCreateDeviceId(),
                    token = token,
                )
            sessionManager.save(session)
            return AppResult.Success(session)
        }
    }
