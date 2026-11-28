package fr.jellypilot.app.core.datastore

/** Connection hints only: never a password or an access token. */
@kotlinx.serialization.Serializable
data class SavedServer(
    val url: String,
    val name: String,
    val username: String,
)
