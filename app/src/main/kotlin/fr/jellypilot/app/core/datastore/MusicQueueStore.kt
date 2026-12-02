package fr.jellypilot.app.core.datastore

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.core.playback.MusicQueueSnapshot
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.musicDataStore by preferencesDataStore(name = "jellypilot_music_queue")

@Singleton
class MusicQueueStore
    constructor(
        private val dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>,
    ) {
        @Inject
        constructor(
            @ApplicationContext context: Context,
        ) : this(context.musicDataStore)

        private val key = stringPreferencesKey("snapshot")

        suspend fun readMusicQueue(): MusicQueueSnapshot? {
            val raw = dataStore.data.first()[key] ?: return null
            return runCatching { Json.decodeFromString<MusicQueueSnapshot>(raw).takeIf { it.isValid() } }.getOrNull()
        }

        suspend fun saveMusicQueue(snapshot: MusicQueueSnapshot) {
            dataStore.edit { it[key] = Json.encodeToString(snapshot) }
        }

        suspend fun clearMusicQueue() {
            dataStore.edit { it.remove(key) }
        }
    }
