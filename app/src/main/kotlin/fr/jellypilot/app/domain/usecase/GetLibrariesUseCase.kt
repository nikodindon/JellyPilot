package fr.jellypilot.app.domain.usecase

import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryRepository
import fr.jellypilot.app.domain.model.MediaLibrary
import javax.inject.Inject

class GetLibrariesUseCase
    @Inject
    constructor(
        private val libraryRepository: LibraryRepository,
    ) {
        suspend operator fun invoke(): AppResult<List<MediaLibrary>> = libraryRepository.libraries()
    }
