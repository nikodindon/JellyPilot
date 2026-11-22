package fr.jellypilot.app.domain.usecase

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.network.ServerAddress
import fr.jellypilot.app.data.repository.AuthRepository
import fr.jellypilot.app.domain.model.ServerInfo
import javax.inject.Inject

class ValidateServerUseCase
    @Inject
    constructor(
        private val authRepository: AuthRepository,
    ) {
        suspend operator fun invoke(address: ServerAddress): AppResult<ServerInfo> =
            authRepository.validateServer(address)
    }
