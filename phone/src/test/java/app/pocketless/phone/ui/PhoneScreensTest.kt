package app.pocketless.phone.ui

import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.pocketless.phone.data.ClaudeModel
import app.pocketless.phone.data.KeyStatus
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders the phone settings screen in each state and checks its controls. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel7)
class PhoneScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private val calls = mutableListOf<String>()

    private fun show(
        keyStatus: KeyStatus = KeyStatus(false, null),
        model: ClaudeModel = ClaudeModel.HAIKU,
        keyError: String? = null,
        test: TestState = TestState.Idle,
    ) = compose.setContent {
        PocketlessTheme {
            SettingsContent(
                keyStatus = keyStatus,
                model = model,
                keyError = keyError,
                test = test,
                onSaveKey = { key, onSaved -> calls += "save:$key"; onSaved() },
                onRemoveKey = { calls += "remove" },
                onSelectModel = { calls += "model:${it.name}" },
                onRunTest = { calls += "test" },
                onOpenUrl = { calls += "url:$it" },
            )
        }
    }

    private fun shot(name: String) = compose.onNode(isRoot()).captureRoboImage("screenshots/$name.png")

    @Test
    fun firstRunAsksForKey() {
        show()
        compose.onNodeWithText("Add your API key to get started").assertExists()
        shot("phone_1_first_run")

        compose.onNode(hasSetTextAction()).performTextInput("sk-ant-api03-fake-0000000000000000")
        compose.onNodeWithText("Save key").performClick()
        compose.onNodeWithText("Get a key").performClick()
        assertEquals(
            listOf("save:sk-ant-api03-fake-0000000000000000", "url:https://console.anthropic.com/settings/keys"),
            calls,
        )
    }

    @Test
    fun invalidKeyShowsError() {
        show(keyError = "Anthropic API keys start with \"sk-ant-\"")
        compose.onNodeWithText("Anthropic API keys start with", substring = true).assertExists()
        shot("phone_2_invalid_key")
    }

    @Test
    fun savedKeyWithPassingTest() {
        show(
            keyStatus = KeyStatus(true, "…wxyz"),
            model = ClaudeModel.SONNET,
            test = TestState.Passed("Hello from your wrist! 👋"),
        )
        compose.onNodeWithText("Ready: your watch can ask Claude").assertExists()
        compose.onNodeWithText("Saved key …wxyz", substring = true).assertExists()
        shot("phone_3_ready")

        compose.onNodeWithText("Opus 5.5").performScrollTo().performClick()
        compose.onNodeWithText("Send test message").performScrollTo().performClick()
        compose.onNodeWithText("Remove key").performScrollTo().performClick()
        assertEquals(listOf("model:OPUS", "test", "remove"), calls)
    }

    @Test
    fun failingTestShowsMessage() {
        show(
            keyStatus = KeyStatus(true, "…wxyz"),
            test = TestState.Failed("Your API key was rejected. Check it in Pocketless on your phone."),
        )
        compose.onNodeWithText("Your API key was rejected", substring = true).performScrollTo().assertExists()
        shot("phone_4_test_failed")
    }

    @Test
    fun testButtonDisabledWithoutKey() {
        show()
        compose.onNodeWithText("Send test message").performScrollTo().performClick()
        assertEquals(emptyList<String>(), calls)
    }
}
