package fr.jellypilot.app.data.repository

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.common.AppResult
import fr.jellypilot.app.core.common.IoDispatcher
import fr.jellypilot.app.core.datastore.SavedServer
import fr.jellypilot.app.core.datastore.SettingsDataStore
import fr.jellypilot.app.core.network.JellyfinClient
import fr.jellypilot.app.core.network.runCatchingApi
import fr.jellypilot.app.core.security.SavedSessionStore
import fr.jellypilot.app.core.security.Session
import fr.jellypilot.app.core.security.SessionManager
import fr.jellypilot.app.data.model.toMediaItem
import fr.jellypilot.app.data.model.toMediaLibrary
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.model.SearchAccount
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.jellyfin.sdk.api.client.extensions.itemsApi
import org.jellyfin.sdk.api.client.extensions.userApi
import org.jellyfin.sdk.api.client.extensions.userViewsApi
import org.jellyfin.sdk.model.api.BaseItemKind
import org.jellyfin.sdk.model.api.ItemFields
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FederatedCatalogRepository
    @Inject
    constructor(
        private val client: JellyfinClient,
        private val sessions: SessionManager,
        private val vault: SavedSessionStore,
        private val settings: SettingsDataStore,
        @ApplicationContext private val context: Context,
        @IoDispatcher private val io: CoroutineDispatcher,
    ) {
        suspend fun accounts(): List<SearchAccount> =
            withContext(io) {
                val saved =
                    try {
                        settings.savedServers.first().mapNotNull(vault::read)
                    } catch (_: java.io.IOException) {
                        emptyList()
                    }
                (listOfNotNull(sessions.current()) + saved).map(::account).distinctBy { it.key }
            }

        fun isActive(account: SearchAccount): Boolean =
            sessions.current()?.let {
                it.serverUrl == account.serverUrl && it.userId == account.userId
            } ?: false

        suspend fun search(
            account: SearchAccount,
            query: String,
            kind: MediaKind?,
            start: Int,
            limit: Int,
        ): AppResult<LibraryPage> =
            withContext(io) {
                runCatchingApi {
                    val session = credentials(account) ?: return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    val page =
                        client
                            .api(session.serverUrl, session.token)
                            .itemsApi
                            .getItems(
                                userId = UUID.fromString(session.userId),
                                searchTerm = query.trim(),
                                recursive = true,
                                startIndex = start,
                                limit = limit,
                                includeItemTypes = types(kind),
                                fields = listOf(ItemFields.PRIMARY_IMAGE_ASPECT_RATIO),
                                enableUserData = true,
                                enableTotalRecordCount = true,
                            ).content
                    AppResult.Success(
                        LibraryPage(page.items.map { it.toMediaItem(session.serverUrl) }, page.totalRecordCount),
                    )
                }
            }

        /** Verify before touching the active session; failure leaves the old account and playback intact. */
        suspend fun activate(account: SearchAccount): AppResult<Unit> =
            withContext(io) {
                runCatchingApi {
                    val session = credentials(account) ?: return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    val user =
                        withTimeoutOrNull(ACCOUNT_TIMEOUT_MS) {
                            client
                                .api(session.serverUrl, session.token)
                                .userApi
                                .getCurrentUser()
                                .content
                        } ?: return@runCatchingApi AppResult.Failure(AppError.Network)
                    if (user.id.toString() !=
                        account.userId
                    ) {
                        return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    }
                    withContext(NonCancellable) {
                        context.stopService(Intent(context, fr.jellypilot.app.feature.music.MusicService::class.java))
                        sessions.save(session)
                        client.invalidate()
                    }
                    AppResult.Success(Unit)
                }
            }

        private fun credentials(account: SearchAccount): Session? {
            val active = sessions.current()?.takeIf { it.serverUrl == account.serverUrl && it.userId == account.userId }
            return active ?: vault
                .read(SavedServer(account.serverUrl, account.serverName, account.userName))
                ?.takeIf { it.userId == account.userId }
        }

        suspend fun home(account: SearchAccount): AppResult<fr.jellypilot.app.domain.model.FederatedHomeData> =
            withContext(io) {
                runCatchingApi {
                    val owner = credentials(account) ?: return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    val api = client.api(owner.serverUrl, owner.token)
                    fetchFederatedHome(api, owner)
                }
            }

        suspend fun libraries(account: SearchAccount): AppResult<List<MediaLibrary>> =
            withContext(io) {
                runCatchingApi {
                    val owner = credentials(account) ?: return@runCatchingApi AppResult.Failure(AppError.Unauthorized)
                    val items =
                        client
                            .api(owner.serverUrl, owner.token)
                            .userViewsApi
                            .getUserViews(userId = UUID.fromString(owner.userId))
                            .content.items
                    AppResult.Success(
                        items
                            .map { it.toMediaLibrary() }
                            .filter { it.name.isNotBlank() }
                            .distinctBy { it.id }
                            .sortedBy { it.collectionType.ordinal },
                    )
                }
            }

        private fun account(session: Session) =
            SearchAccount(session.serverUrl, session.userId, session.serverName, session.userName)

        private fun types(kind: MediaKind?): List<BaseItemKind> =
            when (kind) {
                MediaKind.Movie -> listOf(BaseItemKind.MOVIE)
                MediaKind.Series -> listOf(BaseItemKind.SERIES)
                MediaKind.Album -> listOf(BaseItemKind.MUSIC_ALBUM)
                MediaKind.Audio -> listOf(BaseItemKind.AUDIO)
                else ->
                    listOf(
                        BaseItemKind.MOVIE,
                        BaseItemKind.SERIES,
                        BaseItemKind.EPISODE,
                        BaseItemKind.MUSIC_ALBUM,
                        BaseItemKind.AUDIO,
                    )
            }

        private companion object {
            const val ACCOUNT_TIMEOUT_MS = 15_000L
        }
    }
