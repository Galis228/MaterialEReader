package io.github.galis228.materialereader

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.data.Release
import io.github.galis228.materialereader.data.Updater
import io.github.galis228.materialereader.ui.AppSettingsScreen
import io.github.galis228.materialereader.ui.AppTheme
import io.github.galis228.materialereader.ui.CatalogScreen
import io.github.galis228.materialereader.ui.LibraryScreen
import io.github.galis228.materialereader.ui.ReaderScreen
import io.github.galis228.materialereader.ui.UpdateDialog
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** Volume-key page turns, routed from the activity to the open reader. */
object VolumeKeys {
    @Volatile var enabled = false
    private val _events = MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val events: SharedFlow<Int> = _events
    fun emit(dir: Int) = _events.tryEmit(dir)
}

class MainActivity : ComponentActivity() {
    private var incoming by mutableStateOf<Uri?>(null)
    private var incomingImage by mutableStateOf<Uri?>(null)
    /** A book to open right away (from the home-screen widget). */
    private var openBook by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        io.github.galis228.materialereader.data.CrashLog.install(this)
        io.github.galis228.materialereader.ui.initCustomFont(this)
        route(intent)
        setContent {
            AppTheme {
                val nav = rememberNavController()
                val library = remember { Library.get(this) }
                var update by remember { mutableStateOf<Release?>(null) }

                LaunchedEffect(Unit) {
                    library.dropJournal(this@MainActivity)
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { io.github.galis228.materialereader.data.Cleanup.run(this@MainActivity) }
                    library.dropOrphans()
                    if (library.folders.isNotEmpty()) library.scan()
                    io.github.galis228.materialereader.data.AutoBackup.runIfDue(this@MainActivity)
                    update = Updater.autoCheck(this@MainActivity)
                }
                LaunchedEffect(openBook) {
                    val id = openBook ?: return@LaunchedEffect
                    openBook = null
                    if (library.entry(id) != null) nav.navigate("reader/$id") { popUpTo("library") }
                }
                LaunchedEffect(incoming) {
                    val uri = incoming ?: return@LaunchedEffect
                    incoming = null
                    library.import(uri).onSuccess { nav.navigate("reader/${it.id}") }
                }
                val back by nav.currentBackStackEntryAsState()
                val route = back?.destination?.route
                val simple = io.github.galis228.materialereader.ui.rememberSimpleMode()
                val tabs = remember(simple) { if (simple) MainTab.entries.filter { it.simple } else MainTab.entries }
                val onTab = tabs.any { it.route == route }
                fun go(r: String) = nav.navigate(r) { popUpTo("library") { saveState = true }; launchSingleTop = true; restoreState = true }
                fun tool(id: String, t: String, f: String? = null) = nav.navigate("aitool/$id/$t" + (f?.let { "?f=" + Uri.encode(it) } ?: ""))
                androidx.compose.material3.Scaffold(
                    bottomBar = {
                        androidx.compose.animation.AnimatedVisibility(onTab,
                            enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                            exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut()) {
                            MainNavBar(tabs, route) { go(it.route) }
                        }
                    },
                    contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0),
                ) { _ ->
                androidx.compose.animation.SharedTransitionLayout {
                CompositionLocalProvider(io.github.galis228.materialereader.ui.ai.LocalShared provides this,
                    io.github.galis228.materialereader.ui.ai.LocalOpenLooks provides { id -> nav.navigate("ailooks" + (id?.let { "?id=" + Uri.encode(it) } ?: "")) }) {
                NavHost(
                    nav, startDestination = "library",
                    // between tabs: fade through; deeper screens: Material 3 shared axis
                    enterTransition = { if (isTabSwitch()) fadeThroughIn() else androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(320)) { it / 6 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) },
                    exitTransition = { if (isTabSwitch()) fadeThroughOut() else androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(320)) { -it / 6 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) },
                    popEnterTransition = { if (isTabSwitch()) fadeThroughIn() else androidx.compose.animation.slideInHorizontally(androidx.compose.animation.core.tween(320)) { -it / 6 } + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(220, 60)) },
                    popExitTransition = { if (isTabSwitch()) fadeThroughOut() else androidx.compose.animation.slideOutHorizontally(androidx.compose.animation.core.tween(320)) { it / 6 } + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) },
                ) {
                    composable("library") { TabPage {
                        LibraryScreen(
                            onOpen = { id -> nav.navigate("reader/$id") },
                            onCatalog = { nav.navigate("catalog") },
                            onWords = { go("words") },
                            onSettings = { go("settings") },
                            onStats = { go("stats") },
                            onAiNotes = { go("ai") },
                            onSearch = { nav.navigate("search") },
                            onFindBook = { q -> nav.navigate("catalog?q=" + Uri.encode(q)) },
                            onAiBook = { id -> nav.navigate("ai/$id") },
                        )
                    } }
                    composable("ai") {
                        Anim {
                            TabPage {
                                io.github.galis228.materialereader.ui.AiTabScreen(onBook = { nav.navigate("ai/$it") }, onModels = { nav.navigate("models") },
                                    onOpenAt = { id, b -> nav.navigate("reader/$id?b=$b&c=0") })
                            }
                        }
                    }
                    composable("stats") { TabPage { io.github.galis228.materialereader.ui.StatsScreen(onBack = { nav.popBackStack() }) } }
                    composable("ai/{id}") { e ->
                        val id = e.arguments?.getString("id").orEmpty()
                        Anim {
                            io.github.galis228.materialereader.ui.ai.AiBookHub(id, onBack = { nav.popBackStack() }, onOpenTool = { t, f -> tool(id, t, f) },
                                onOpenAt = { b -> nav.navigate("reader/$id?b=$b&c=0") }, onModels = { nav.navigate("models") })
                        }
                    }
                    composable("aitool/{id}/{tool}?f={f}&a={a}&z={z}", arguments = listOf(
                        androidx.navigation.navArgument("f") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null },
                        androidx.navigation.navArgument("a") { type = androidx.navigation.NavType.IntType; defaultValue = -1 },
                        androidx.navigation.navArgument("z") { type = androidx.navigation.NavType.IntType; defaultValue = -1 },
                    )) { e ->
                        val id = e.arguments?.getString("id").orEmpty()
                        val f = e.arguments?.getString("f")
                        val back = { nav.popBackStack(); Unit }
                        val at: (Int) -> Unit = { b -> nav.navigate("reader/$id?b=$b&c=0") }
                        val open: (String, String?) -> Unit = { t, x -> tool(id, t, x) }
                        Anim {
                            when (e.arguments?.getString("tool")) {
                                "map" -> io.github.galis228.materialereader.ui.ai.CharacterMapScreen(id, f, back, at, open)
                                "time" -> io.github.galis228.materialereader.ui.ai.TimelineScreen(id, f, back, at, open)
                                "recap" -> io.github.galis228.materialereader.ui.ai.RecapScreen(id, back, at, open)
                                "ref" -> io.github.galis228.materialereader.ui.ai.ReferenceScreen(id, f, back, at, open)
                                "places" -> io.github.galis228.materialereader.ui.ai.PlacesScreen(id, f, back, at, open)
                                "themes" -> io.github.galis228.materialereader.ui.ai.ThemesScreen(id, back, at, open)
                                "plot" -> io.github.galis228.materialereader.ui.ai.PlotScreen(id, back, at)
                                "similar" -> io.github.galis228.materialereader.ui.ai.SimilarScreen(id, back) { q -> nav.navigate("catalog?q=" + Uri.encode(q)) }
                                "page" -> {
                                    val pos = remember(id) { library.entry(id)?.position ?: 0 }
                                    val a0 = e.arguments?.getInt("a")?.takeIf { it >= 0 } ?: pos
                                    val z0 = e.arguments?.getInt("z")?.takeIf { it > a0 } ?: (a0 + 6)
                                    io.github.galis228.materialereader.ui.ai.PageAnalysisScreen(id, a0, z0, f, back)
                                }
                                else -> LaunchedEffect(Unit) { nav.popBackStack() }
                            }
                        }
                    }
                    composable("models") { Anim { io.github.galis228.materialereader.ui.ai.ModelsScreen(onBack = { nav.popBackStack() }) } }
                    composable("ailooks?id={id}", arguments = listOf(androidx.navigation.navArgument("id") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null })) { e ->
                        io.github.galis228.materialereader.ui.ai.AiLooksScreen(e.arguments?.getString("id"), onBack = { nav.popBackStack() })
                    }
                    composable(
                        "reader/{id}?b={b}&c={c}",
                        arguments = listOf(
                            androidx.navigation.navArgument("b") { type = androidx.navigation.NavType.IntType; defaultValue = -1 },
                            androidx.navigation.navArgument("c") { type = androidx.navigation.NavType.IntType; defaultValue = 0 },
                        ),
                    ) { entry ->
                        val b = entry.arguments?.getInt("b") ?: -1
                        val rid = entry.arguments?.getString("id").orEmpty()
                        ReaderScreen(
                            id = rid, onBack = { nav.popBackStack() },
                            onAppSettings = { nav.navigate("settings") },
                            startAt = if (b >= 0) b to (entry.arguments?.getInt("c") ?: 0) else null,
                            onOpenBook = { next -> nav.navigate("reader/$next") { popUpTo("reader/{id}?b={b}&c={c}") { inclusive = true } } },
                            onAiTool = { t, f, a, z -> nav.navigate("aitool/$rid/$t?" + listOfNotNull(f?.let { "f=" + Uri.encode(it) }, a?.let { "a=$it" }, z?.let { "z=$it" }).joinToString("&")) },
                            onAiHub = { nav.navigate("ai/$rid") },
                        )
                    }
                    composable("search") {
                        io.github.galis228.materialereader.ui.GlobalSearchScreen(onBack = { nav.popBackStack() },
                            onOpenAt = { id, b, c -> nav.navigate("reader/$id?b=$b&c=$c") })
                    }
                    composable("catalog?q={q}", arguments = listOf(androidx.navigation.navArgument("q") { type = androidx.navigation.NavType.StringType; nullable = true; defaultValue = null })) { e ->
                        CatalogScreen(onBack = { nav.popBackStack() }, onOpenBook = { id -> nav.navigate("reader/$id") }, initialQuery = e.arguments?.getString("q"))
                    }
                    composable("settings") { TabPage { AppSettingsScreen(onBack = { nav.popBackStack() }) } }
                    composable("words") { TabPage { io.github.galis228.materialereader.ui.WordsScreen(onBack = { nav.popBackStack() }, onQuotes = { nav.navigate("quotes") }, onOpenAt = { id, b -> nav.navigate("reader/$id?b=$b&c=0") }) } }
                    composable("quotes") { io.github.galis228.materialereader.ui.QuotesScreen(onBack = { nav.popBackStack() }, onOpenAt = { id, b, c -> nav.navigate("reader/$id?b=$b&c=$c") }) }
                }
                }
                }
                }
                update?.let { UpdateDialog(it) { update = null } }
                io.github.galis228.materialereader.ui.UndoHost()
                var crash by remember { mutableStateOf(io.github.galis228.materialereader.data.CrashLog.pending(this@MainActivity)) }
                crash?.let { report ->
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { io.github.galis228.materialereader.data.CrashLog.clear(this@MainActivity); crash = null },
                        title = { androidx.compose.material3.Text("Приложение закрылось с ошибкой") },
                        text = { androidx.compose.material3.Text("В прошлый раз Material eReader упал. Отправь отчёт разработчику — по нему ошибку найти намного проще. В отчёте только технические данные, без твоих книг.") },
                        confirmButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                io.github.galis228.materialereader.ui.share(this@MainActivity, report, "Отчёт об ошибке Material eReader")
                                io.github.galis228.materialereader.data.CrashLog.clear(this@MainActivity); crash = null
                            }) { androidx.compose.material3.Text("Отправить отчёт") }
                        },
                        dismissButton = {
                            androidx.compose.material3.TextButton(onClick = {
                                io.github.galis228.materialereader.data.CrashLog.clear(this@MainActivity); crash = null
                            }) { androidx.compose.material3.Text("Закрыть") }
                        },
                    )
                }
                incomingImage?.let { img ->
                    val target = remember(img) { io.github.galis228.materialereader.ui.PendingCover.take() }
                    io.github.galis228.materialereader.ui.SharedCoverDialog(img, target) { incomingImage = null }
                }
            }
        }
    }

    private fun incomingUri(i: Intent?): Uri? = when (i?.action) {
        Intent.ACTION_VIEW -> i.data
        Intent.ACTION_SEND -> if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") i.getParcelableExtra(Intent.EXTRA_STREAM)
        else -> null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route(intent)
    }

    /** Books go to the library; a shared picture becomes a cover. */
    private fun route(i: Intent?) {
        i?.getStringExtra(io.github.galis228.materialereader.data.ContinueWidget.EXTRA_BOOK)?.let { openBook = it; i.removeExtra(io.github.galis228.materialereader.data.ContinueWidget.EXTRA_BOOK); return }
        val uri = incomingUri(i) ?: return
        val type = i?.type ?: contentResolver.getType(uri)
        if (type?.startsWith("image/") == true) incomingImage = uri else incoming = uri
    }

    /** When Android needs memory: the pictures, laid-out pages, a parsed book kept for reopening and an idle on-device model go first. */
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) io.github.galis228.materialereader.ui.BookImages.clear()
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
            io.github.galis228.materialereader.ui.clearPageCache()
            io.github.galis228.materialereader.ui.LocalCovers.clear()
            io.github.galis228.materialereader.data.Library.get(this).dropCache()
            io.github.galis228.materialereader.ai.Ai.get(this).local.trim()
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (VolumeKeys.enabled) when (keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> { VolumeKeys.emit(1); return true }
            KeyEvent.KEYCODE_VOLUME_UP -> { VolumeKeys.emit(-1); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (VolumeKeys.enabled && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP)) return true
        return super.onKeyUp(keyCode, event)
    }
}
