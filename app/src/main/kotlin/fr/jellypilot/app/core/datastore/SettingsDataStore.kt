package fr.jellypilot.app.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.core.designsystem.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "jellypilot_prefs")

/**
 * Non-secret application preferences. Secrets (access token) live in
 * [fr.jellypilot.app.core.security.TokenStore] encrypted with the Android Keystore.
 */
@Singleton
class SettingsDataStore
    @Inject
    constructor(
        @ApplicationContext private val context: Context,
    ) {
        private object Keys {
            val themeMode = stringPreferencesKey("theme_mode")
            val dynamicColor = booleanPreferencesKey("dynamic_color")
            val onboardingDone = booleanPreferencesKey("onboarding_done")
            val serverUrl = stringPreferencesKey("server_url")
            val serverName = stringPreferencesKey("server_name")
            val serverVersion = stringPreferencesKey("server_version")
            val userId = stringPreferencesKey("user_id")
            val userName = stringPreferencesKey("user_name")
            val deviceId = stringPreferencesKey("device_id")
            val savedServers = stringPreferencesKey("saved_servers")
            val videoQueue = stringPreferencesKey("video_queue")
            val videoQuality = stringPreferencesKey("video_quality")
        }

        val settings: Flow<AppSettings> =
            context.dataStore.data
                .catch {
                    emit(
                        androidx.datastore.preferences.core
                            .emptyPreferences(),
                    )
                }.map { prefs ->
                    AppSettings(
                        themeMode = prefs[Keys.themeMode]?.let(::parseThemeMode) ?: ThemeMode.Dark,
                        dynamicColor = prefs[Keys.dynamicColor] ?: false,
                        onboardingDone = prefs[Keys.onboardingDone] ?: false,
                        serverUrl = prefs[Keys.serverUrl],
                        serverName = prefs[Keys.serverName],
                        serverVersion = prefs[Keys.serverVersion],
                        userId = prefs[Keys.userId],
                        userName = prefs[Keys.userName],
                        videoQuality =
                            fr.jellypilot.app.domain.model.PlaybackQuality.fromStored(
                                prefs[Keys.videoQuality],
                            ),
                    )
                }

        suspend fun current(): AppSettings = settings.first()

        suspend fun setVideoQuality(quality: fr.jellypilot.app.domain.model.PlaybackQuality) {
            context.dataStore.edit { it[Keys.videoQuality] = quality.name }
        }

        suspend fun readVideoQueue(): fr.jellypilot.app.core.playback.RandomVideoQueue? {
            val raw = context.dataStore.data.first()[Keys.videoQueue] ?: return null
            return runCatching {
                Json.decodeFromString<fr.jellypilot.app.core.playback.RandomVideoQueue>(
                    raw,
                )
            }.getOrNull()
        }

        suspend fun saveVideoQueue(queue: fr.jellypilot.app.core.playback.RandomVideoQueue) {
            context.dataStore.edit { it[Keys.videoQueue] = Json.encodeToString(queue) }
        }

        val savedServers: Flow<List<SavedServer>> =
            context.dataStore.data.map { prefs ->
                runCatching {
                    Json.decodeFromString<List<SavedServer>>(
                        prefs[Keys.savedServers] ?: "[]",
                    )
                }.getOrDefault(emptyList())
            }

        suspend fun rememberServer(
            server: SavedServer,
            onlyIfMissing: Boolean = false,
        ) {
            context.dataStore.edit { prefs ->
                if (onlyIfMissing && prefs[Keys.savedServers] != null) return@edit
                val previous =
                    runCatching {
                        Json.decodeFromString<List<SavedServer>>(prefs[Keys.savedServers] ?: "[]")
                    }.getOrDefault(emptyList())
                prefs[Keys.savedServers] =
                    Json.encodeToString(
                        listOf(server) + previous.filterNot { it.url == server.url && it.username == server.username },
                    )
            }
        }

        suspend fun forgetServer(server: SavedServer) {
            context.dataStore.edit { prefs ->
                val previous =
                    runCatching {
                        Json.decodeFromString<List<SavedServer>>(prefs[Keys.savedServers] ?: "[]")
                    }.getOrDefault(emptyList())
                prefs[Keys.savedServers] =
                    Json.encodeToString(previous.filterNot { it.url == server.url && it.username == server.username })
            }
        }

        val searchHistory: Flow<List<String>> =
            context.dataStore.data.map { prefs ->
                runCatching {
                    Json.decodeFromString<List<String>>(
                        prefs[historyKey(prefs)] ?: "[]",
                    )
                }.getOrDefault(emptyList())
            }

        suspend fun rememberSearch(query: String) {
            if (query.isBlank()) return
            context.dataStore.edit { prefs ->
                val key = historyKey(prefs)
                val previous =
                    runCatching {
                        Json.decodeFromString<List<String>>(
                            prefs[key] ?: "[]",
                        )
                    }.getOrDefault(emptyList())
                prefs[key] =
                    Json.encodeToString(
                        SearchHistory.remember(previous, query),
                    )
            }
        }

        suspend fun clearSearchHistory() {
            context.dataStore.edit { it.remove(historyKey(it)) }
        }

        private fun historyKey(prefs: Preferences) =
            stringPreferencesKey("search_history_${prefs[Keys.serverUrl]}_${prefs[Keys.userId]}")

        suspend fun setOnboardingDone(done: Boolean = true) {
            context.dataStore.edit { it[Keys.onboardingDone] = done }
        }

        suspend fun setServer(
            url: String,
            name: String,
            version: String,
        ) {
            context.dataStore.edit {
                it[Keys.serverUrl] = url
                it[Keys.serverName] = name
                it[Keys.serverVersion] = version
            }
        }

        suspend fun setUser(
            userId: String,
            userName: String,
        ) {
            context.dataStore.edit {
                it[Keys.userId] = userId
                it[Keys.userName] = userName
            }
        }

        suspend fun clearSession() {
            context.dataStore.edit {
                it.remove(Keys.videoQueue)
                it.remove(Keys.userId)
                it.remove(Keys.userName)
                it.remove(Keys.serverUrl)
                it.remove(Keys.serverName)
                it.remove(Keys.serverVersion)
            }
        }

        suspend fun setThemeMode(mode: ThemeMode) {
            context.dataStore.edit { it[Keys.themeMode] = mode.name }
        }

        suspend fun setDynamicColor(enabled: Boolean) {
            context.dataStore.edit { it[Keys.dynamicColor] = enabled }
        }

        /** Persistent, non-secret device identifier used in the MediaBrowser Authorization header. */
        suspend fun getOrCreateDeviceId(): String {
            val existing = context.dataStore.data.first()[Keys.deviceId]
            if (!existing.isNullOrBlank()) return existing
            val generated = UUID.randomUUID().toString()
            context.dataStore.edit { prefs ->
                if (prefs[Keys.deviceId].isNullOrBlank()) prefs[Keys.deviceId] = generated
            }
            return context.dataStore.data.first()[Keys.deviceId] ?: generated
        }

        private fun parseThemeMode(value: String): ThemeMode =
            runCatching { ThemeMode.valueOf(value) }.getOrDefault(ThemeMode.Dark)
    }
