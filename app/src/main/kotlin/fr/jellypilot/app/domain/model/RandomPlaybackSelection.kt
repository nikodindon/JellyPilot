package fr.jellypilot.app.domain.model

data class RandomPlaybackSelection(
    val item: MediaItem,
    val parentId: String,
    val options: LibraryOptions = LibraryOptions(),
)
