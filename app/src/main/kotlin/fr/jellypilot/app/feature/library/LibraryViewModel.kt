package fr.jellypilot.app.feature.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.LibraryRepository
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.usecase.GetLibrariesUseCase
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class LibraryUiState(
    val isLoadingLibraries: Boolean = true,
    val libraries: List<MediaLibrary> = emptyList(),
    val selected: MediaLibrary? = null,
    val error: AppError? = null,
    val options: fr.jellypilot.app.domain.model.LibraryOptions =
        fr.jellypilot.app.domain.model
            .LibraryOptions(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LibraryViewModel
    @Inject
    constructor(
        private val getLibraries: GetLibrariesUseCase,
        private val libraryRepository: LibraryRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow(LibraryUiState())
        val state: StateFlow<LibraryUiState> = _state.asStateFlow()

        private val selectedLibrary = MutableStateFlow<MediaLibrary?>(null)
        private val options =
            MutableStateFlow(
                fr.jellypilot.app.domain.model
                    .LibraryOptions(),
            )

        val items: Flow<PagingData<MediaItem>> =
            selectedLibrary
                .filterNotNull()
                .combine(options) { library, selectedOptions -> library to selectedOptions }
                .flatMapLatest { (library, selectedOptions) ->
                    Pager(
                        config =
                            PagingConfig(
                                pageSize = 30,
                                initialLoadSize = 60,
                                prefetchDistance = 8,
                                enablePlaceholders = false,
                            ),
                        pagingSourceFactory = { libraryRepository.pagingSource(library, selectedOptions) },
                    ).flow
                }.cachedIn(viewModelScope)

        init {
            loadLibraries()
        }

        fun selectLibrary(library: MediaLibrary) {
            selectedLibrary.value = library
            _state.update { it.copy(selected = library) }
        }

        fun retry() = loadLibraries()

        fun setOptions(value: fr.jellypilot.app.domain.model.LibraryOptions) {
            options.value = value
            _state.update { it.copy(options = value) }
        }

        private fun loadLibraries() {
            viewModelScope.launch {
                _state.update { it.copy(isLoadingLibraries = true, error = null) }
                when (val result = getLibraries()) {
                    is AppResult.Success -> {
                        val libraries = result.data
                        val preferred =
                            libraries.firstOrNull { it.collectionType == CollectionType.Movies }
                                ?: libraries.firstOrNull()
                        selectedLibrary.value = preferred
                        _state.update {
                            it.copy(
                                isLoadingLibraries = false,
                                libraries = libraries,
                                selected = preferred,
                                error = null,
                            )
                        }
                    }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(isLoadingLibraries = false, error = result.error)
                        }
                }
            }
        }
    }
