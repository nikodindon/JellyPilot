package fr.jellypilot.app.domain.usecase

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.data.repository.AuthRepository
import fr.jellypilot.app.domain.model.ServerInfo
import javax.inject.Inject

class SignInUseCase
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) {
        suspend operator fun invoke(
            serverUrl: String,
            serverInfo: ServerInfo,
            username: String,
            password: String,
        ): AppResult<Session> = authRepository.signIn(serverUrl, serverInfo, username, password)
    }
