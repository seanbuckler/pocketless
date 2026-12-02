package app.pocketless.wear

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.material3.MaterialTheme
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders every watch screen state on a large round Wear OS display (Robolectric,
 * real Android framework code on the JVM) and saves screenshots under
 * wear/build/outputs/roborazzi. Also checks each button calls the right action.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
class WearScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(state: AskUiState) = compose.setContent { Watch { Screen(state) } }

    @Composable
    private fun Screen(state: AskUiState) = AskScreen(
        state = state,
        onListen = { calls += "listen" },
        onType = { calls += "type" },
        onRetry = { calls += "retry" },
        onNew = { calls += "new" },
    )

    @Composable
    private fun Watch(content: @Composable () -> Unit) = MaterialTheme { AppScaffold { content() } }

    @Test
    fun idle() {
        show(AskUiState.Idle)
        compose.onNodeWithText("Ask Claude anything").assertExists()
        compose.onRoot().captureRoboImage("screenshots/wear_1_idle.png")
        compose.onNodeWithText("Speak").performClick()
        compose.onNodeWithText("Type").performClick()
        assertEquals(listOf("listen", "type"), calls)
    }

    @Test
    fun thinking() {
        show(AskUiState.Thinking("How far away is Voyager 1?"))
        compose.onNodeWithText("Asking Claude…").assertExists()
        compose.onRoot().captureRoboImage("screenshots/wear_2_thinking.png")
    }

    @Test
    fun answered() {
        show(
            AskUiState.Answered(
                question = "How far away is Voyager 1?",
                answer = "About 25 billion kilometers from Earth: light from it takes roughly 23 hours to reach us.",
            ),
        )
        compose.onNodeWithText("About 25 billion", substring = true).assertExists()
        compose.onRoot().captureRoboImage("screenshots/wear_3_answered.png")
        compose.onNodeWithText("Follow up").performClick()
        compose.onNodeWithText("New question").performClick()
        assertEquals(listOf("listen", "new"), calls)
    }

    @Test
    fun failed() {
        show(
            AskUiState.Failed(
                question = "How far away is Voyager 1?",
                message = "Can't reach your phone. Make sure Pocketless is installed there and Bluetooth is on.",
            ),
        )
        compose.onRoot().captureRoboImage("screenshots/wear_4_error.png")
        compose.onNodeWithText("Try again").performClick()
        compose.onNodeWithText("Start over").performClick()
        assertEquals(listOf("retry", "new"), calls)
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onRoot() =
        onNode(androidx.compose.ui.test.isRoot())
}
