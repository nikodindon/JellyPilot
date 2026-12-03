package fr.jellypilot.app.domain.model

import fr.jellypilot.app.core.common.AppError

/** Public origin only: credentials never reach UI state or navigation. */
data class SearchAccount(
    val serverUrl: String,
    val userId: String,
    val serverName: String,
    val userName: String,
) {
    val key: String get() = "${serverUrl.length}:$serverUrl$userId"
    val label: String get() = "$serverName · $userName"
}

data class SearchHit(
    val account: SearchAccount,
    val item: MediaItem,
) {
    val key: String get() = "${account.key}:${item.id}"
}

data class SearchSource(
    val account: SearchAccount,
    val offset: Int = 0,
    val total: Int? = null,
    val exhausted: Boolean = false,
    val error: AppError? = null,
) {
    val hasMore: Boolean get() = !exhausted && (total == null || offset < total)

    fun received(
        count: Int,
        total: Int,
    ): SearchSource =
        copy(
            offset = offset + count,
            total = total,
            exhausted = count == 0 || offset + count >= total,
            error = null,
        )
}
