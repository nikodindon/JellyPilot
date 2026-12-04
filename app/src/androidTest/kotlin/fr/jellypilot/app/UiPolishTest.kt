package fr.jellypilot.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import fr.jellypilot.app.core.designsystem.component.PlaybackQueueRow
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.core.designsystem.theme.ThemeMode
import fr.jellypilot.app.domain.model.LibraryOptions
import fr.jellypilot.app.domain.model.LibrarySort
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.feature.detail.DetailChildCard
import fr.jellypilot.app.feature.library.LibraryFiltersSheet
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class UiPolishTest {
    @Test
    fun artistCardOpensItsScopedAlbumCatalogue() {
        var opened: String? = null
        val artist = MediaItem("artist-id", "AC/DC", MediaKind.Other)
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.music.MusicBrowseContent(
                    fr.jellypilot.app.feature.music
                        .MusicBrowseState(items = listOf(artist), loading = false, ended = true),
                    null,
                    {},
                    { opened = it.id },
                    {},
                    {},
                )
            }
        }
        composeRule.onNodeWithText("AC/DC").performClick()
        composeRule.runOnIdle { assertEquals("artist-id", opened) }
    }

    @Test
    fun albumBrowseRetryPreservesTheExistingAlbums() {
        var retries = 0
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.music.MusicBrowseContent(
                    fr.jellypilot.app.feature.music.MusicBrowseState(
                        items = listOf(MediaItem("album", "Back in Black", MediaKind.Album)),
                        loading = false,
                        error = fr.jellypilot.app.core.common.AppError.Network,
                    ),
                    "AC/DC",
                    {},
                    {},
                    {},
                    { retries++ },
                )
            }
        }
        composeRule.onNodeWithText("Back in Black").assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.action_retry)).performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun nextEpisodeLookupErrorsOfferRetry() {
        var retries = 0
        val plan =
            io.mockk.mockk<fr.jellypilot.app.domain.model.PlaybackPlan> {
                io.mockk.every { episodeNumber } returns 1
                io.mockk.every { offlineDownloadId } returns null
            }
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.player.NextEpisodeStatus(
                    fr.jellypilot.app.feature.player
                        .PlayerUiState(plan = plan, isEnded = true, nextEpisodeError = true),
                    { retries++ },
                )
            }
        }
        composeRule.onNodeWithText(text(R.string.player_next_lookup_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.action_retry)).performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun downloadBatchShowsCountAndWaitsForConfirmation() {
        var confirmed = 0
        val parent = MediaItem("album", "Test album", MediaKind.Album)
        val preview =
            fr.jellypilot.app.feature.downloads.DownloadBatchPreview(
                parent,
                "https://example.com",
                "user",
                items = listOf(MediaItem("one", "One", MediaKind.Audio), MediaItem("two", "Two", MediaKind.Audio)),
                loading = false,
            )
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.downloads
                    .DownloadBatchDialog(preview, true, {}, { confirmed++ }, {}, {})
            }
        }
        composeRule
            .onNodeWithText(
                InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.download_batch_count, 2),
            ).assertIsDisplayed()
        composeRule.runOnIdle { assertEquals(0, confirmed) }
        composeRule.onNodeWithText(text(R.string.download_batch_confirm)).performClick()
        composeRule.runOnIdle { assertEquals(1, confirmed) }
    }

    @Test
    fun downloadBatchCannotStartWhilePreparing() {
        val preview =
            fr.jellypilot.app.feature.downloads.DownloadBatchPreview(
                MediaItem("season", "Season", MediaKind.Season),
                "https://example.com",
                "user",
            )
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.downloads
                    .DownloadBatchDialog(preview, true, {}, {}, {}, {})
            }
        }
        composeRule.onNodeWithText(text(R.string.download_batch_confirm)).assertIsNotEnabled()
    }

    @Test
    fun incompleteDownloadsCannotBePlayedAndOfferRetry() {
        var retries = 0
        val entry =
            fr.jellypilot.app.feature.downloads.OfflineDownload(
                "test",
                "https://example.com",
                "user",
                "user",
                "Server",
                fr.jellypilot.app.domain.model.MediaItem(
                    "item",
                    "Incomplete",
                    fr.jellypilot.app.domain.model.MediaKind.Movie,
                ),
                status = fr.jellypilot.app.feature.downloads.DownloadStatus.Failed,
                failure = fr.jellypilot.app.feature.downloads.DownloadFailure.Network,
            )
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.downloads
                    .DownloadRow(entry, false, {}, { retries++ }, {}, {})
            }
        }
        composeRule.onNodeWithText(text(R.string.download_play)).assertDoesNotExist()
        composeRule.onNodeWithText(text(R.string.action_retry)).performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun searchAccountFiltersAllowAllServersAndIndividualAccounts() {
        val first =
            fr.jellypilot.app.domain.model
                .SearchAccount("https://one.example", "alice", "One", "Alice")
        val second =
            fr.jellypilot.app.domain.model
                .SearchAccount("https://two.example", "bob", "Two", "Bob")
        var selected: String? = first.key
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.search.SearchAccountFilters(listOf(first, second), false, first.key, {
                    selected =
                        it
                })
            }
        }
        composeRule.onNodeWithText(text(R.string.search_all_servers)).performClick()
        composeRule.runOnIdle { assertEquals(null, selected) }
        composeRule.onNodeWithText(second.label).performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(second.key, selected) }
    }

    @Test
    fun remoteSearchOpenCannotBeConfirmedTwiceWhileVerifyingAccess() {
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.search
                    .SearchAccountDialog("Other · Account", true, false, {}, {})
            }
        }
        composeRule.onNodeWithText(text(R.string.search_switch_confirm)).assertIsNotEnabled()
        composeRule.onNodeWithText(text(R.string.search_switch_cancel)).assertIsNotEnabled()
    }

    @Test
    fun musicQueueProgressAndPartialFailureAreActionable() {
        var retries = 0
        composeRule.setContent {
            JellyPilotTheme {
                androidx.compose.foundation.layout.Column {
                    fr.jellypilot.app.feature.music
                        .MusicQueueStatus(true, 800, true, { retries++ })
                }
            }
        }
        composeRule
            .onNodeWithText(
                InstrumentationRegistry.getInstrumentation().targetContext.getString(
                    R.string.music_queue_loading_count,
                    800,
                ),
            ).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.music_queue_load_failed)).assertIsDisplayed()
        composeRule.onNodeWithText(text(R.string.action_retry)).performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun qualitySheetSelectsALowBandwidthPreset() {
        var selected: fr.jellypilot.app.domain.model.PlaybackQuality? = null
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.player
                    .VideoQualitySheet(fr.jellypilot.app.domain.model.PlaybackQuality.Original, false, {}, {
                        selected =
                            it
                    })
            }
        }
        composeRule.onNodeWithText(text(R.string.quality_very_low)).performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(fr.jellypilot.app.domain.model.PlaybackQuality.VeryLow, selected) }
    }

    @Test
    fun qualitySelectionIsDisabledDuringAChange() {
        composeRule.setContent {
            JellyPilotTheme {
                fr.jellypilot.app.feature.player.VideoQualitySheet(
                    fr.jellypilot.app.domain.model.PlaybackQuality.Low,
                    true,
                    {},
                    {},
                )
            }
        }
        composeRule.onNodeWithText(text(R.string.quality_low)).performScrollTo().assertIsNotEnabled()
    }

    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    private fun text(id: Int) = composeRule.activity.getString(id)

    @Test
    fun filtersRemainUsableWithLargeFont() {
        var result: LibraryOptions? = null
        composeRule.setContent {
            val density = androidx.compose.ui.platform.LocalDensity.current
            androidx.compose.runtime.CompositionLocalProvider(
                androidx.compose.ui.platform.LocalDensity provides
                    androidx.compose.ui.unit
                        .Density(density.density, 1.5f),
            ) {
                JellyPilotTheme { LibraryFiltersSheet(LibraryOptions(), {}, { result = it }) }
            }
        }
        composeRule.onNodeWithText(text(R.string.library_sort_name)).performScrollTo().performClick()
        composeRule.onNodeWithText(text(R.string.filters_apply)).performScrollTo().performClick()
        composeRule.runOnIdle { assertEquals(LibrarySort.Name, result?.sort) }
    }

    @Test
    fun filtersApplyOnlyWhenConfirmed() {
        var result: LibraryOptions? = null
        composeRule.setContent { JellyPilotTheme { LibraryFiltersSheet(LibraryOptions(), {}, { result = it }) } }
        composeRule.onNodeWithText(text(R.string.library_sort_name)).performClick()
        composeRule.onNodeWithText(text(R.string.library_favorites)).performClick()
        assertEquals(null, result)
        composeRule.onNodeWithText(text(R.string.filters_apply)).performClick()
        composeRule.runOnIdle { assertEquals(LibraryOptions(sort = LibrarySort.Name, favoritesOnly = true), result) }
    }

    @Test
    fun filtersResetBeforeApplying() {
        var result: LibraryOptions? = null
        composeRule.setContent {
            JellyPilotTheme {
                LibraryFiltersSheet(LibraryOptions(favoritesOnly = true, unplayedOnly = true), {}, {
                    result =
                        it
                })
            }
        }
        composeRule.onNodeWithText(text(R.string.filters_reset)).performClick()
        composeRule.onNodeWithText(text(R.string.filters_apply)).performClick()
        composeRule.runOnIdle { assertEquals(LibraryOptions(), result) }
    }

    @Test
    fun queueMenuMovesAndRemovesAnItem() {
        var moves = 0
        var removals = 0
        composeRule.setContent {
            JellyPilotTheme(themeMode = ThemeMode.Light) {
                PlaybackQueueRow("Track", "Artist", 2, false, {}, {}, { moves++ }, { removals++ })
            }
        }
        val options = composeRule.activity.getString(R.string.queue_options, "Track")
        composeRule.onNodeWithContentDescription(options).performClick()
        composeRule.onNodeWithText(text(R.string.queue_move_down)).performClick()
        composeRule.runOnIdle { assertEquals(1, moves) }
        composeRule.onNodeWithContentDescription(options).performClick()
        composeRule.onNodeWithText(text(R.string.queue_remove)).performClick()
        composeRule.runOnIdle { assertEquals(1, removals) }
    }

    @Test
    fun episodePlayDoesNotOpenTheDetailAndTrackDoesNotShowEpisodeNumber() {
        var opens = 0
        var plays = 0
        val track =
            MediaItem(
                "track",
                "Track",
                MediaKind.Audio,
                indexNumber = 1,
                parentIndexNumber = 1,
                runtimeTicks = 1200000000L,
            )
        composeRule.setContent { JellyPilotTheme { DetailChildCard(track, { opens++ }, { plays++ }) } }
        composeRule.onNodeWithText("Track").assertIsDisplayed()
        composeRule.onAllNodesWithText("S01 E01", substring = true).assertCountEquals(0)
        composeRule.onNodeWithContentDescription(text(R.string.action_play)).performClick()
        composeRule.runOnIdle {
            assertEquals(1, plays)
            assertEquals(0, opens)
        }
        composeRule.onNodeWithText("Track").performClick()
        composeRule.runOnIdle { assertEquals(1, opens) }
    }
}
