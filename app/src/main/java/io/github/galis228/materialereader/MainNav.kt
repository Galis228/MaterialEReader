package io.github.galis228.materialereader

import androidx.compose.animation.AnimatedContentScope
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavBackStackEntry
import io.github.galis228.materialereader.ai.AiHistory
import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.ui.ai.LocalNavAnim
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The main tabs at the bottom: Книги / Статистика / ИИ / Слова / Настройки. */
enum class MainTab(val route: String, val label: String, val icon: ImageVector, val selectedIcon: ImageVector, val simple: Boolean) {
    BOOKS("library", "Книги", Icons.AutoMirrored.Rounded.LibraryBooks, Icons.AutoMirrored.Rounded.LibraryBooks, true),
    STATS("stats", "Статистика", Icons.Outlined.Insights, Icons.Rounded.Insights, false),
    AI("ai", "ИИ", Icons.Outlined.AutoAwesome, Icons.Rounded.AutoAwesome, false),
    WORDS("words", "Слова", Icons.Outlined.School, Icons.Rounded.School, false),
    SETTINGS("settings", "Настройки", Icons.Outlined.Settings, Icons.Rounded.Settings, true),
}

private val tabRoutes = MainTab.entries.map { it.route }.toSet()

@Composable
fun MainNavBar(tabs: List<MainTab>, route: String?, onTab: (MainTab) -> Unit) {
    val ctx = LocalContext.current
    // the AI counter: answers and books the AI read on since the tab was last opened
    val notes by remember { AiHistory.get(ctx) }.all.collectAsState()
    val version by remember { IntelRepo.get(ctx) }.version.collectAsState()
    val fresh by produceState(0, notes, version, route) {
        value = withContext(Dispatchers.IO) {
            val seen = ctx.getSharedPreferences("ai_seen", 0).getLong("tab", 0L)
            if (seen == 0L) return@withContext 0
            val books = File(ctx.filesDir, "intel").listFiles()?.count { it.name.indexOf('.') == it.name.length - 5 && it.lastModified() > seen } ?: 0
            books + notes.count { it.createdAt > seen && it.kind == "Вопрос" }
        }
    }
    NavigationBar {
        tabs.forEach { t ->
            val sel = route == t.route
            NavigationBarItem(selected = sel, onClick = { if (!sel) onTab(t) }, label = { Text(t.label) },
                icon = {
                    BadgedBox(badge = { if (t == MainTab.AI && fresh > 0 && !sel) Badge { Text(if (fresh > 99) "99+" else "$fresh") } }) {
                        Icon(if (sel) t.selectedIcon else t.icon, null)
                    }
                })
        }
    }
}

fun AnimatedContentTransitionScope<NavBackStackEntry>.isTabSwitch() =
    initialState.destination.route in tabRoutes && targetState.destination.route in tabRoutes

/** Material fade-through between tabs. */
fun fadeThroughIn(): EnterTransition = fadeIn(tween(210, 90)) + scaleIn(tween(210, 90), initialScale = .94f)
fun fadeThroughOut(): ExitTransition = fadeOut(tween(90))

/** Lets screens inside take part in shared-element (container transform) transitions. */
@Composable
fun AnimatedContentScope.Anim(content: @Composable () -> Unit) = CompositionLocalProvider(LocalNavAnim provides this, content = content)

/** A tab's screen: leaves room for the bottom bar, which already covers the gesture area, and hides back arrows. */
@Composable
fun TabPage(content: @Composable () -> Unit) {
    val nav = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    androidx.compose.foundation.layout.Box(
        androidx.compose.ui.Modifier.fillMaxSize().padding(bottom = 80.dp + nav).consumeWindowInsets(androidx.compose.foundation.layout.WindowInsets.navigationBars),
    ) { CompositionLocalProvider(io.github.galis228.materialereader.ui.LocalInTab provides true, content = content) }
}
