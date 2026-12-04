package fr.jellypilot.app.feature.library

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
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
    val randomLoading: Boolean = false,
    val randomError: AppError? = null,
    val randomItem: MediaItem? = null,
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
        private val itemRepository: fr.jellypilot.app.data.repository.ItemRepository,
        private val saved: SavedStateHandle = SavedStateHandle(),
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

        fun playRandom() {
            val current = _state.value
            val library = current.selected ?: return
            if (current.randomLoading) return
            _state.update { it.copy(randomLoading = true, randomError = null, randomItem = null) }
            viewModelScope.launch {
                val result = itemRepository.randomPlayable(library.id, current.options)
                if (_state.value.selected?.id != library.id || _state.value.options != current.options) {
                    _state.update { it.copy(randomLoading = false) }
                    return@launch
                }
                when (result) {
                    is AppResult.Success -> _state.update { it.copy(randomLoading = false, randomItem = result.data) }
                    is AppResult.Failure -> _state.update { it.copy(randomLoading = false, randomError = result.error) }
                }
            }
        }

        fun consumeRandom() {
            _state.update { it.copy(randomItem = null) }
        }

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
                        val requested = saved.get<String>("libraryId")
                        if (requested != null && libraries.none { it.id == requested }) {
                            selectedLibrary.value = null
                            _state.update {
                                it.copy(
                                    isLoadingLibraries = false,
                                    libraries = libraries,
                                    selected = null,
                                    error = AppError.NotFound,
                                )
                            }
                            return@launch
                        }
                        val preferred =
                            libraries.firstOrNull { it.id == saved.get<String>("libraryId") }
                                ?: libraries.firstOrNull { it.collectionType == CollectionType.Movies }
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
