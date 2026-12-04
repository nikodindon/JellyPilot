package fr.jellypilot.app.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DownloadsViewModel
    @Inject
    constructor(
        private val repository: DownloadRepository,
        sessions: SessionManager,
    ) : ViewModel() {
        val entries =
            combine(repository.entries, sessions.session) { entries, owner ->
                entries.filter { owner != null && it.belongsTo(owner.serverUrl, owner.userId) }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
        val busy = MutableStateFlow(false)
        val error = MutableStateFlow(false)
        val queued = MutableStateFlow(false)

        fun enqueue(
            item: MediaItem,
            unmeteredOnly: Boolean,
        ) = operate {
            repository.enqueue(item, unmeteredOnly)
            queued.value = true
        }

        fun retry(id: String) = operate { repository.retry(id) }

        fun retryArtwork(id: String) = operate { repository.retryArtwork(id) }

        fun cancel(id: String) = operate { repository.cancel(id) }

        fun cancelPending(ids: List<String>) = operate { repository.cancelPending(ids) }

        fun delete(id: String) = operate { repository.delete(id) }

        private fun operate(action: suspend () -> Unit) {
            if (busy.value) return
            busy.value = true
            error.value = false
            viewModelScope.launch {
                try {
                    action()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (
                    _: java.io.IOException,
                ) {
                    error.value = true
                } catch (
                    _: IllegalStateException,
                ) {
                    error.value = true
                } finally {
                    busy.value = false
                }
            }
        }
    }
