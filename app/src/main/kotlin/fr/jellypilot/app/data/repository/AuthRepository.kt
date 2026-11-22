package fr.jellypilot.app.data.repository

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.ServerAddress
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.domain.model.AuthUser
import fr.jellypilot.app.domain.model.QuickConnectSession
import fr.jellypilot.app.domain.model.ServerInfo

interface AuthRepository {
    suspend fun validateServer(address: ServerAddress): AppResult<ServerInfo>

    suspend fun publicUsers(serverUrl: String): AppResult<List<AuthUser>>

    suspend fun signIn(
        serverUrl: String,
        serverInfo: ServerInfo,
        username: String,
        password: String,
    ): AppResult<Session>

    suspend fun quickConnectEnabled(serverUrl: String): Boolean

    suspend fun quickConnectStart(serverUrl: String): AppResult<QuickConnectSession>

    suspend fun quickConnectPoll(
        serverUrl: String,
        secret: String,
    ): AppResult<Boolean>

    suspend fun signInQuickConnect(
        serverUrl: String,
        serverInfo: ServerInfo,
        secret: String,
    ): AppResult<Session>

    suspend fun signOut()
}
