package io.github.galis228.materialereader.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.data.BookEntry
import io.github.galis228.materialereader.parse.BookFormat
import io.github.galis228.materialereader.ui.AppTheme
import io.github.galis228.materialereader.ui.ai.AiLooks
import io.github.galis228.materialereader.ui.ai.BookCtx
import io.github.galis228.materialereader.ui.ai.LookPreview
import io.github.galis228.materialereader.ui.ai.MiniPreview
import org.json.JSONObject
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every look of every AI screen, drawn from a small made-up book (test/resources/regression/intel.json).
 * A crash fails the test; the pictures go to app/build/outputs/roborazzi to look at before a release.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h850dp-xxhdpi")
class ScreensTest {
    @get:Rule val compose = createComposeRule()

    private val intel = Intel.fromJson("test", JSONObject(javaClass.getResource("/regression/intel.json")!!.readText()))
    private val entry = BookEntry("test", "Имение", "Автор для теста", BookFormat.FB2, "test.fb2", false, 20, 1000, position = 19, progress = 1f)
    private val bc = BookCtx(entry, intel, 20)

    @Test fun everyLookOfEveryScreen() {
        var current by mutableStateOf<Pair<String, Int>?>(null)
        compose.setContent {
            AppTheme {
                current?.let { (k, l) -> key(k, l) { MiniPreview(392.dp, 760.dp, 392.dp) { LookPreview(k, l, bc) } } }
            }
        }
        for (screen in AiLooks.SCREENS) for (look in screen.vars.indices) {
            current = screen.key to look
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/look_${screen.key}_$look.png")
        }
    }
}
