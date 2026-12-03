package fr.jellypilot.app.feature.downloads

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.repository.ItemRepository
import fr.jellypilot.app.domain.model.MediaItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

data class DownloadBatchPreview(
    val parent: MediaItem,
    val serverUrl: String,
    val userId: String,
    val items: List<MediaItem> = emptyList(),
    val loading: Boolean = true,
    val failed: Boolean = false,
) {
    val canConfirm: Boolean get() = !loading && !failed && items.isNotEmpty()
}

@HiltViewModel
class DownloadBatchViewModel
    @Inject
    constructor(
        private val catalog: ItemRepository,
        private val downloads: DownloadRepository,
        private val sessions: SessionManager,
    ) : ViewModel() {
        val preview = MutableStateFlow<DownloadBatchPreview?>(null)
        val busy = MutableStateFlow(false)
        val result = MutableStateFlow<DownloadBatchResult?>(null)
        val error = MutableStateFlow(false)
        private var preparation: Job? = null

        fun prepare(parent: MediaItem) {
            if (busy.value || !parent.isDownloadGroup()) return
            preparation?.cancel()
            val owner = sessions.current() ?: return
            val pending = DownloadBatchPreview(parent, owner.serverUrl, owner.userId)
            preview.value = pending
            result.value = null
            error.value = false
            preparation =
                viewModelScope.launch {
                    val response = withTimeoutOrNull(PREVIEW_TIMEOUT_MS) { catalog.children(parent.id) }
                    val sameOwner =
                        sessions.current()?.let { it.serverUrl == owner.serverUrl && it.userId == owner.userId } == true
                    preview.value =
                        if (response is AppResult.Success && sameOwner) {
                            pending.copy(items = downloadChildren(parent.kind, response.data), loading = false)
                        } else {
                            pending.copy(loading = false, failed = true)
                        }
                }
        }

        fun dismiss() {
            preparation?.cancel()
            preview.value = null
        }

        fun confirm(unmeteredOnly: Boolean) {
            val pending = preview.value ?: return
            if (busy.value || !pending.canConfirm) return
            if (sessions.current()?.let { it.serverUrl == pending.serverUrl && it.userId == pending.userId } != true) {
                preview.value = null
                error.value = true
                return
            }
            busy.value = true
            preview.value = null
            viewModelScope.launch {
                try {
                    result.value =
                        downloads.enqueueBatch(pending.items, unmeteredOnly, pending.serverUrl, pending.userId)
                } catch (
                    cancelled: CancellationException,
                ) {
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

        private companion object {
            const val PREVIEW_TIMEOUT_MS = 30_000L
        }
    }
