package fr.jellypilot.app

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Density
import coil3.request.ImageRequest
import fr.jellypilot.app.core.common.AppError
import fr.jellypilot.app.core.designsystem.theme.JellyPilotTheme
import fr.jellypilot.app.domain.model.HomeAccountRows
import fr.jellypilot.app.domain.model.HomeData
import fr.jellypilot.app.domain.model.MediaItem
import fr.jellypilot.app.domain.model.MediaKind
import fr.jellypilot.app.domain.model.SearchAccount
import fr.jellypilot.app.domain.model.SearchHit
import fr.jellypilot.app.feature.home.FederatedHomeContent
import fr.jellypilot.app.feature.home.FederatedHomeState
import fr.jellypilot.app.feature.home.HomeAccountBlock
import fr.jellypilot.app.feature.home.HomeScopePicker
import fr.jellypilot.app.feature.home.scopedArtwork
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test

class FederatedHomeUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()
    private val first = SearchAccount("https://one.example", "alice", "One", "Alice")
    private val second = SearchAccount("https://two.example", "bob", "Two", "Bob")
    private val movie = MediaItem("same-id", "Shared movie", MediaKind.Movie)

    @Test
    fun duplicateIdsOpenTheCardFromTheCorrectAccount() {
        var opened: SearchHit? = null
        val sources =
            listOf(
                first,
                second,
            ).map { HomeAccountRows(it, HomeData(latest = listOf(movie)), loading = false) }
        composeRule.setContent {
            JellyPilotTheme {
                FederatedHomeContent(FederatedHomeState(true, sources), {}, {}, { opened = it })
            }
        }
        composeRule.onNodeWithTag("federated-home-list").performScrollToIndex(2)
        composeRule
            .onNode(
                hasText(movie.name) and hasAnyAncestor(hasTestTag("home-source-${second.key}")),
            ).performClick()
        composeRule.runOnIdle { assertEquals(second, opened?.account) }
    }

    @Test
    fun failedAccountKeepsItsReceivedCardsAndCanRetry() {
        var retries = 0
        composeRule.setContent {
            JellyPilotTheme {
                HomeAccountBlock(
                    HomeAccountRows(first, HomeData(latest = listOf(movie)), loading = false, error = AppError.Network),
                    { retries++ },
                    {},
                )
            }
        }
        composeRule.onNodeWithText(movie.name).assertIsDisplayed()
        composeRule.onNodeWithText(composeRule.activity.getString(R.string.action_retry)).performClick()
        composeRule.runOnIdle { assertEquals(1, retries) }
    }

    @Test
    fun homeScopeButtonsRemainUsableWithLargeFont() {
        var all = false
        composeRule.setContent {
            JellyPilotTheme {
                CompositionLocalProvider(
                    LocalDensity provides Density(LocalDensity.current.density, fontScale = 1.5f),
                ) {
                    Column { HomeScopePicker(false) { all = it } }
                }
            }
        }
        composeRule
            .onNodeWithText(
                composeRule.activity.getString(R.string.search_all_servers),
            ).assertIsDisplayed()
            .performClick()
        composeRule.runOnIdle { assertEquals(true, all) }
    }

    @Test
    fun imageCacheIdentityIsDifferentForTwoUsersOnTheSameServer() {
        var a: ImageRequest? = null
        var b: ImageRequest? = null
        composeRule.setContent {
            a = scopedArtwork("https://one.example/Items/id/Images/Primary", first)
            b =
                scopedArtwork(
                    "https://one.example/Items/id/Images/Primary",
                    first.copy(userId = "other", userName = "Other"),
                )
            Text("Image scope")
        }
        composeRule.runOnIdle {
            assertNotNull(a?.diskCacheKey)
            assertNotNull(b?.diskCacheKey)
            assertNotEquals(a?.diskCacheKey, b?.diskCacheKey)
        }
    }
}
