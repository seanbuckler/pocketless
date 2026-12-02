package app.pocketless.wear

import android.os.Looper
import android.speech.RecognizerIntent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.testing.TestTileClient
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImageComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.data.SmallImageComplicationData
import app.pocketless.wear.complication.AskComplicationService
import app.pocketless.wear.tile.AskTileService
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.Instant
import java.util.concurrent.Executor
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.WearOSLargeRound)
class WearComponentsTest {

    @Test(timeout = 60_000)
    fun launchingTheAppGoesStraightToSpeechRecognition() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val started = shadowOf(controller.get()).nextStartedActivityForResult
        assertNotNull("app should start listening immediately", started)
        assertEquals(RecognizerIntent.ACTION_RECOGNIZE_SPEECH, started.intent.action)
        assertEquals(RecognizerIntent.LANGUAGE_MODEL_FREE_FORM, started.intent.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL))
        controller.pause().stop().destroy()
    }

    @Test(timeout = 60_000)
    fun recreatingTheActivityDoesNotListenAgain() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        shadowOf(controller.get()).nextStartedActivityForResult // consume the first launch
        controller.recreate()
        val again = shadowOf(controller.get()).nextStartedActivityForResult
        assertEquals("rotation/recreation must not re-open the mic", null, again)
    }

    @Test(timeout = 60_000)
    fun tileHasAnAskButtonThatOpensTheApp() {
        val client = TestTileClient(AskTileService(), Executor { it.run() })
        val future = client.requestTile(RequestBuilders.TileRequest.Builder().build())
        // The tile service is bound on Robolectric's main looper; let it run until the tile arrives.
        repeat(200) { if (!future.isDone) shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) }
        val tile = future.get(1, TimeUnit.SECONDS)
        val root = tile.tileTimeline!!.timelineEntries.single().layout!!.root as LayoutElementBuilders.Column
        val button = root.contents.filterIsInstance<LayoutElementBuilders.Box>().single()
        val action = button.modifiers!!.clickable!!.onClick as ActionBuilders.LaunchAction
        assertEquals(MainActivity::class.java.name, action.androidActivity!!.className)
        assertEquals(ApplicationProvider.getApplicationContext<android.content.Context>().packageName, action.androidActivity!!.packageName)
        assertEquals("Ask Claude", button.modifiers!!.semantics!!.contentDescription!!.value)
    }

    @Test(timeout = 60_000)
    fun complicationProvidesAllDeclaredTypes() {
        val service = Robolectric.buildService(AskComplicationService::class.java).create().get()
        val shortText = service.getPreviewData(ComplicationType.SHORT_TEXT) as ShortTextComplicationData
        assertEquals("Ask", shortText.text.getTextAt(service.resources, Instant.now()).toString())
        assertTrue(service.getPreviewData(ComplicationType.MONOCHROMATIC_IMAGE) is MonochromaticImageComplicationData)
        assertTrue(service.getPreviewData(ComplicationType.SMALL_IMAGE) is SmallImageComplicationData)
        assertEquals(null, service.getPreviewData(ComplicationType.LONG_TEXT))
    }
}
