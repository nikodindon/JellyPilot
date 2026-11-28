package fr.jellypilot.app.feature.detail

import androidx.compose.runtime.Immutable
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.usecase.GetItemDetailUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
data class DetailUiState(
    val randomItem: MediaItem? = null,
    val randomLoading: Boolean = false,
    val item: MediaItem? = null,
    val similar: List<MediaItem> = emptyList(),
    val isLoading: Boolean = true,
    val error: AppError? = null,
    val children: List<MediaItem> = emptyList(),
    val childrenLoading: Boolean = false,
    val childrenError: AppError? = null,
    val updating: Boolean = false,
    val actionError: AppError? = null,
)

@HiltViewModel
class DetailViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        private val getItemDetail: GetItemDetailUseCase,
        private val itemRepository: ItemRepository,
    ) : ViewModel() {
        private val itemId: String = requireNotNull(savedStateHandle.get<String>("itemId"))

        private val _state = MutableStateFlow(DetailUiState())
        val state: StateFlow<DetailUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                getItemDetail.cached(itemId).collect { cached ->
                    if (cached != null) {
                        _state.update { it.copy(item = cached, isLoading = it.item == null) }
                    }
                }
            }
            load()
        }

        fun retry() = load()

        fun toggleFavorite() = updateItem(favorite = true)

        fun togglePlayed() = updateItem(favorite = false)

        fun playRandom() {
            if (_state.value.randomLoading) return
            _state.update { it.copy(randomLoading = true, actionError = null) }
            viewModelScope.launch {
                when (val result = itemRepository.randomPlayable(itemId)) {
                    is AppResult.Success -> _state.update { it.copy(randomItem = result.data, randomLoading = false) }
                    is AppResult.Failure -> _state.update { it.copy(actionError = result.error, randomLoading = false) }
                }
            }
        }

        fun consumeRandom() {
            _state.update { it.copy(randomItem = null) }
        }

        private fun updateItem(favorite: Boolean) {
            val item = _state.value.item ?: return
            if (_state.value.updating) return
            _state.update { it.copy(updating = true, actionError = null) }
            viewModelScope.launch {
                val result =
                    if (favorite) {
                        itemRepository.setFavorite(
                            itemId,
                            !item.favorite,
                        )
                    } else {
                        itemRepository.setPlayed(itemId, !item.played)
                    }
                when (result) {
                    is AppResult.Success -> _state.update { it.copy(item = result.data, updating = false) }
                    is AppResult.Failure -> _state.update { it.copy(updating = false, actionError = result.error) }
                }
            }
        }

        private fun load() {
            viewModelScope.launch {
                _state.update { it.copy(isLoading = it.item == null, error = null) }
                when (val result = getItemDetail(itemId)) {
                    is AppResult.Success -> {
                        _state.update {
                            it.copy(
                                item = result.data.item,
                                similar = result.data.similar,
                                isLoading = false,
                                error = null,
                            )
                        }
                        if (result.data.item.kind in
                            listOf(MediaKind.Series, MediaKind.Season, MediaKind.Album)
                        ) {
                            loadChildren()
                        }
                    }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(isLoading = false, error = result.error)
                        }
                }
            }
        }

        fun loadChildren() {
            if (_state.value.childrenLoading) return
            viewModelScope.launch {
                _state.update { it.copy(childrenLoading = true, childrenError = null) }
                when (val result = itemRepository.children(itemId)) {
                    is AppResult.Success -> _state.update { it.copy(children = result.data, childrenLoading = false) }
                    is AppResult.Failure ->
                        _state.update {
                            it.copy(
                                childrenError = result.error,
                                childrenLoading = false,
                            )
                        }
                }
            }
        }
    }
