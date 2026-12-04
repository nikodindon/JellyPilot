package fr.jellypilot.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.data.repository.PlaylistEntry
import fr.jellypilot.app.data.repository.PlaylistSummary
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.feature.music.PlaylistContent
import fr.jellypilot.app.feature.music.PlaylistState
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class PlaylistUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val playlist = PlaylistSummary("list", "Test playlist")
    private val track = MediaItem("track", "Track", MediaKind.Audio)

    @Test
    fun duplicateTracksTargetTheCorrectOccurrence() {
        var removed: PlaylistEntry? = null
        val entries = listOf(PlaylistEntry("a", track), PlaylistEntry("b", track))
        composeRule.setContent {
            JellyPilotTheme {
                PlaylistContent(
                    PlaylistState(selected = playlist, entries = entries, entryTotal = 2),
                    "Test account",
                    false,
                    {},
                    {},
                    {},
                    {},
                    {},
                    { removed = it },
                    { _, _ -> },
                    { _, _ -> },
                )
            }
        }
        composeRule.onAllNodesWithText(composeRule.activity.getString(R.string.playlist_remove))[1].performClick()
        composeRule.runOnIdle { assertEquals("b", removed?.entryId) }
    }

    @Test
    fun busyPlaylistDisablesRepeatedCreation() {
        composeRule.setContent {
            JellyPilotTheme {
                PlaylistContent(
                    PlaylistState(busy = true),
                    "Test account",
                    false,
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    { _, _ -> },
                    { _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.playlist_create)).assertIsNotEnabled()
    }

    @Test
    fun addingRequiresASuccessfullyLoadedAudioSource() {
        composeRule.setContent {
            JellyPilotTheme {
                PlaylistContent(
                    PlaylistState(playlists = listOf(playlist)),
                    "Test account",
                    true,
                    {},
                    {},
                    {},
                    {},
                    {},
                    {},
                    { _, _ -> },
                    { _, _ -> },
                )
            }
        }
        composeRule.onNodeWithText(playlist.name).assertIsNotEnabled()
    }
}
