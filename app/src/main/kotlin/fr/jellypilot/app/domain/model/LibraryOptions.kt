package fr.jellypilot.app.domain.model

enum class LibrarySort { Recent, Name, Year, Rating }

data class LibraryOptions(
    val sort: LibrarySort = LibrarySort.Recent,
    val favoritesOnly: Boolean = false,
    val unplayedOnly: Boolean = false,
)
