package fr.jellypilot.app.feature.downloads

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.downloadDataStore by preferencesDataStore(name = "jellypilot_downloads")

/** Index only: credentials are resolved from the encrypted session vault when a worker starts. */
@Singleton
class DownloadStore
    constructor(
        private val dataStore: androidx.datastore.core.DataStore<androidx.datastore.preferences.core.Preferences>,
    ) {
        @Inject
        constructor(
            @ApplicationContext context: Context,
        ) : this(context.downloadDataStore)

        private val key = stringPreferencesKey("entries")
        private val json = Json { ignoreUnknownKeys = true }
        val entries = dataStore.data.map { prefs -> decode(prefs[key]) }

        suspend fun find(id: String): OfflineDownload? = entries.first().firstOrNull { it.id == id }

        suspend fun put(entry: OfflineDownload) {
            putAll(listOf(entry))
        }

        suspend fun putAll(entries: List<OfflineDownload>) {
            val ids = entries.map { it.id }.toSet()
            dataStore.edit { prefs ->
                prefs[key] =
                    json.encodeToString(decode(prefs[key]).filterNot { it.id in ids } + entries)
            }
        }

        suspend fun update(
            id: String,
            change: (OfflineDownload) -> OfflineDownload,
        ) {
            dataStore.edit { prefs ->
                prefs[key] = json.encodeToString(decode(prefs[key]).map { if (it.id == id) change(it) else it })
            }
        }

        suspend fun remove(id: String) {
            dataStore.edit { prefs ->
                prefs[key] =
                    json.encodeToString(decode(prefs[key]).filterNot { it.id == id })
            }
        }

        suspend fun cancelActive(
            serverUrl: String,
            userId: String,
            ids: Set<String>,
        ): List<String> {
            val cancelled = mutableListOf<String>()
            dataStore.edit { prefs ->
                prefs[key] =
                    json.encodeToString(
                        decode(prefs[key]).map { entry ->
                            val active = entry.status in listOf(DownloadStatus.Queued, DownloadStatus.Running)
                            if (entry.id in ids && entry.belongsTo(serverUrl, userId) && active) {
                                cancelled.add(entry.id)
                                entry.copy(status = DownloadStatus.Cancelled, failure = null)
                            } else {
                                entry
                            }
                        },
                    )
            }
            return cancelled
        }

        private fun decode(raw: String?): List<OfflineDownload> =
            runCatching { json.decodeFromString<List<OfflineDownload>>(raw ?: "[]") }.getOrDefault(emptyList())
    }
