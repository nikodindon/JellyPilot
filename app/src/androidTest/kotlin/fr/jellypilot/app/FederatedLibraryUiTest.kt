package fr.jellypilot.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.domain.model.CollectionType
import fr.jellypilot.app.domain.model.MediaLibrary
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.feature.library.FederatedLibraryContent
import fr.jellypilot.app.feature.library.FederatedLibraryState
import fr.jellypilot.app.feature.library.LibraryAccountRows
import fr.jellypilot.app.feature.library.ScopedLibrary
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FederatedLibraryUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val first = SearchAccount("https://one.example", "alice", "One", "Alice")
    private val other = first.copy(userId = "bob", userName = "Bob")
    private val library = MediaLibrary("same-id", "Films", CollectionType.Movies)

    @Test
    fun duplicateLibrariesOpenTheirOriginalAccount() {
        var opened: ScopedLibrary? = null
        composeRule.setContent {
            JellyPilotTheme {
                FederatedLibraryContent(
                    FederatedLibraryState(
                        allServers = true,
                        sources =
                            listOf(first, other).map {
                                LibraryAccountRows(it, listOf(library), loading = false)
                            },
                    ),
                    {},
                    {},
                    { opened = it },
                )
            }
        }
        composeRule.onNodeWithTag("library:${other.key}:${library.id}").performClick()
        composeRule.runOnIdle { assertEquals(other, opened?.account) }
    }

    @Test
    fun failedSourceRetainsLibrariesAndOffersIndependentRetry() {
        var retried: String? = null
        composeRule.setContent {
            JellyPilotTheme {
                FederatedLibraryContent(
                    FederatedLibraryState(
                        allServers = true,
                        sources =
                            listOf(
                                LibraryAccountRows(first, listOf(library), loading = false, error = AppError.Network),
                            ),
                    ),
                    {},
                    { retried = it },
                    {},
                )
            }
        }
        composeRule.onNodeWithTag("library:${first.key}:${library.id}").assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.action_retry)).performClick()
        composeRule.runOnIdle { assertEquals(first.key, retried) }
    }
}
