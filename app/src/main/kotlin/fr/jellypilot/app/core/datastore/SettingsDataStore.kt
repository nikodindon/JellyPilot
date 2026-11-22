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
                    )
                }

        suspend fun current(): AppSettings = settings.first()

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
