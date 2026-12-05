package io.github.galis228.materialereader.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.galis228.materialereader.ui.AppTheme
import io.github.galis228.materialereader.ui.FeatureCard
import io.github.galis228.materialereader.ui.Features
import io.github.galis228.materialereader.ui.FeaturesScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** «Что умеет приложение»: the first screen and every feature card with its example draw without crashing. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w392dp-h3200dp-xxhdpi")
class FeaturesScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun everyGroupAndCard() {
        assertTrue(Features.groups.all { g -> g.features.isNotEmpty() && g.features.all { it.title.isNotBlank() && it.where.isNotBlank() } })
        var group by mutableStateOf<Int?>(null)
        compose.setContent {
            AppTheme {
                val g = group
                if (g == null) FeaturesScreen {}
                else key(g) {
                    Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.surface) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Features.groups[g].features.forEach { FeatureCard(it, Color(Features.groups[g].hue)) }
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/features_home.png")
        for (i in Features.groups.indices) {
            group = i
            compose.waitForIdle()
            compose.onRoot().captureRoboImage("build/outputs/roborazzi/features_${Features.groups[i].key}.png")
        }
    }
}
