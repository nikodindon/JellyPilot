package fr.jellypilot.app.core.datastore

internal object SearchHistory {
    private const val MAX_LENGTH = 120
    private const val MAX_ENTRIES = 10

    fun remember(
        previous: List<String>,
        query: String,
    ): List<String> {
        val clean = query.trim().take(MAX_LENGTH)
        if (clean.isBlank()) return previous
        return (listOf(clean) + previous.filterNot { it.equals(clean, ignoreCase = true) }).take(MAX_ENTRIES)
    }
}
