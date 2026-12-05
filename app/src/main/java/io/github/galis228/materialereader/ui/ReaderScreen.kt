@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package io.github.galis228.materialereader.ui

import androidx.compose.foundation.layout.BoxScope
import io.github.galis228.materialereader.parse.NoteRef
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitEachGesture
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.clickable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.galis228.materialereader.VolumeKeys
import io.github.galis228.materialereader.data.Bookmark
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.data.AmbientSound
import io.github.galis228.materialereader.data.PageAnim
import io.github.galis228.materialereader.data.ReadMode
import io.github.galis228.materialereader.data.ReaderSettings
import io.github.galis228.materialereader.data.ReaderTheme
import io.github.galis228.materialereader.data.TapAction
import io.github.galis228.materialereader.data.SettingsRepo
import io.github.galis228.materialereader.data.ReadingSpeed
import io.github.galis228.materialereader.parse.Block
import io.github.galis228.materialereader.parse.ParsedBook
import io.github.galis228.materialereader.parse.countWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.offset
import androidx.compose.animation.core.tween
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt


private sealed interface LoadState {
    data object Loading : LoadState
    data class Ready(val book: ParsedBook) : LoadState
    data class Failed(val message: String) : LoadState
}

@Composable
fun ReaderScreen(id: String, onBack: () -> Unit, onAppSettings: () -> Unit = {}, startAt: Pair<Int, Int>? = null, onOpenBook: (String) -> Unit = {},
                 onAiTool: (tool: String, focus: String?, from: Int?, to: Int?) -> Unit = { _, _, _, _ -> }, onAiHub: () -> Unit = {}) {
    val ctx = LocalContext.current
    val library = remember { Library.get(ctx) }
    val repo = remember { SettingsRepo(ctx) }
    val settings by repo.settings.collectAsState(initial = null)
    val entry = remember(id) { library.entry(id) }
    LaunchedEffect(id) { kotlinx.coroutines.delay(1500); io.github.galis228.materialereader.data.Reminders.updateShortcuts(ctx) }
    val settingsScope = rememberCoroutineScope()
    val common = settings ?: run { Box(Modifier.fillMaxSize()); return }
    // a book may keep its own font, size and colors
    var bookPrefs by remember(id) { mutableStateOf(entry?.bookPrefs.orEmpty()) }
    val s = io.github.galis228.materialereader.data.BookPrefs.apply(common, bookPrefs)
    // Night theme by the clock: re-checked every minute while reading
    val nightNow by produceState(isNightHour(s.nightFrom, s.nightTo), s.nightFrom, s.nightTo) { while (true) { value = isNightHour(s.nightFrom, s.nightTo); kotlinx.coroutines.delay(60_000) } }
    val darkRoom = rememberDarkRoom(s.nightByLight)
    val shown = if ((s.autoNight && nightNow) || (s.nightByLight && darkRoom)) s.copy(theme = io.github.galis228.materialereader.data.ReaderTheme.NIGHT, textColor = 0L, bgColor = 0L) else s
    val colors = pageColors(shown, MaterialTheme.colorScheme)
    val onSettings: (ReaderSettings) -> Unit = { new ->
        if (bookPrefs.isBlank()) { val base = s; settingsScope.launch { repo.update(new, base) } }
        else {
            val bp = io.github.galis228.materialereader.data.BookPrefs.of(new); bookPrefs = bp
            settingsScope.launch { library.setBookPrefs(id, bp); repo.update(io.github.galis228.materialereader.data.BookPrefs.keepCommon(new, common), common) }
        }
    }
    val onPerBook: (Boolean) -> Unit = { on ->
        val bp = if (on) io.github.galis228.materialereader.data.BookPrefs.of(s) else ""
        bookPrefs = bp; settingsScope.launch { library.setBookPrefs(id, bp) }
    }

    if (entry?.isComic == true) {
        ComicReader(entry, s, colors, onSettings, onBack, onOpenBook)
        return
    }

    val state by produceState<LoadState>(LoadState.Loading, id) {
        value = runCatching { LoadState.Ready(library.open(id)) }
            .getOrElse { LoadState.Failed(it.message ?: "Не удалось открыть книгу") }
    }

    Box(Modifier.fillMaxSize().background(colors.bg)) {
        when (val st = state) {
            LoadState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center), color = colors.accent)
            is LoadState.Failed -> Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(st.message, color = colors.text, textAlign = TextAlign.Center)
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = onBack) { Text("Назад") }
            }
            is LoadState.Ready -> BookReader(
                id = id, book = st.book, startBlock = startAt?.first ?: entry?.position ?: 0, startOffset = if (startAt != null) 0 else entry?.offset ?: 0,
                startChar = startAt?.second ?: entry?.charPos ?: 0, settings = s, colors = colors, onSettings = onSettings, onBack = onBack, onAppSettings = onAppSettings,
                onAiTool = onAiTool, onAiHub = onAiHub, lastOpenedAt = entry?.lastOpenedAt ?: 0L,
                perBook = bookPrefs.isNotBlank(), onPerBook = onPerBook, onOpenBook = onOpenBook,
            )
        }
    }
}

/** What the panels need from either reading mode. */
class ReaderController {
    var block by mutableIntStateOf(0)
    var char by mutableIntStateOf(0)
    var sliderValue by mutableFloatStateOf(0f)
    var sliderMax by mutableFloatStateOf(1f)
    var pageLabel by mutableStateOf("")
    var ticks: List<Float> = emptyList()
    var jumpToSlider: (Float) -> Unit = {}
    var jumpTo: (block: Int, char: Int) -> Unit = { _, _ -> }
    var turn: (dir: Int) -> Unit = {}
    var visibleText: () -> String = { "" }
    /** Blocks on screen now: first until last (exclusive). */
    var visibleBlocks: () -> IntRange = { block until block + 1 }
    /** Pages left until the next chapter (page mode only). */
    var pagesToChapter by mutableStateOf<Int?>(null)
    /** Auto-scroll running (scroll mode). */
    var autoScroll by mutableStateOf(false)
}

/**
 * True while the room is dark, by the light sensor. It waits a few seconds before switching either way and needs clearly
 * more light to switch back, so a hand over the sensor or a passing lamp doesn't flip the theme.
 */
@Composable
private fun rememberDarkRoom(enabled: Boolean): Boolean {
    val ctx = LocalContext.current
    var dark by remember { mutableStateOf(false) }
    DisposableEffect(enabled) {
        val sm = ctx.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_LIGHT)
        if (!enabled || sm == null || sensor == null) { dark = false; return@DisposableEffect onDispose { } }
        var since = 0L; var want = false
        val l = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(e: android.hardware.SensorEvent) {
                val lux = e.values.firstOrNull() ?: return
                val w = if (dark) lux < 25f else lux < 4f
                val now = System.currentTimeMillis()
                if (w != want) { want = w; since = now }
                if (want != dark && now - since > 4_000) dark = want
            }
            override fun onAccuracyChanged(s: android.hardware.Sensor?, a: Int) {}
        }
        sm.registerListener(l, sensor, android.hardware.SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(l) }
    }
    return dark
}

private fun isNightHour(from: Int = 21, to: Int = 7): Boolean {
    val h = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return if (from > to) h >= from || h < to else h in from until to
}

@OptIn(FlowPreview::class)
@Composable
private fun BookReader(
    id: String, book: ParsedBook, startBlock: Int, startOffset: Int, startChar: Int,
    settings: ReaderSettings, colors: PageColors,
    onSettings: (ReaderSettings) -> Unit, onBack: () -> Unit, onAppSettings: () -> Unit,
    onAiTool: (tool: String, focus: String?, from: Int?, to: Int?) -> Unit = { _, _, _, _ -> }, onAiHub: () -> Unit = {}, lastOpenedAt: Long = 0L,
    perBook: Boolean = false, onPerBook: (Boolean) -> Unit = {}, onOpenBook: (String) -> Unit = {},
) {
    val ctx = LocalContext.current
    val library = Library.get(ctx)
    val scope = rememberCoroutineScope()
    val ctl = remember { ReaderController().apply { block = startBlock.coerceIn(0, (book.blocks.size - 1).coerceAtLeast(0)); char = startChar } }
    var uiVisible by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<Sheet?>(null) }
    // the menu inside the book: the shade's tiles and settings, the capsule's card
    var shadeOpen by remember { mutableStateOf(false) }
    var shadePane by remember { mutableStateOf<RPane?>(null) }
    var capCard by remember { mutableStateOf<RPane?>(null) }
    var capMore by remember { mutableStateOf(false) }
    LaunchedEffect(uiVisible) { if (!uiVisible) { shadeOpen = false; shadePane = null; capCard = null; capMore = false } }
    var rootW by remember { mutableFloatStateOf(1f) }
    var rootH by remember { mutableFloatStateOf(1f) }
    var paragraph by remember { mutableIntStateOf(0) }
    var aiPreset by remember { mutableStateOf<String?>(null) }
    var aiAsk by remember { mutableStateOf<String?>(null) }
    var aiRecap by remember { mutableStateOf(false) }
    var recapPlaque by remember { mutableStateOf(!settings.simpleMode && lastOpenedAt > 0 && System.currentTimeMillis() - lastOpenedAt > 36 * 3_600_000L && startBlock > 10) }
    LaunchedEffect(recapPlaque) { if (recapPlaque) { kotlinx.coroutines.delay(15_000); recapPlaque = false } }
    var searchQuery by remember { mutableStateOf("") }
    // Background sound lives as long as the book is open
    DisposableEffect(settings.ambient) {
        AmbientSound.play(settings.ambient, settings.ambientVolume)
        onDispose { AmbientSound.stop() }
    }
    LaunchedEffect(settings.ambientVolume) { AmbientSound.setVolume(settings.ambientVolume) }
    // Bedtime: the screen warms up and dims over the timer, then the position is saved and the page goes dark
    var bedtimeEnd by remember { mutableStateOf<Long?>(null) }
    var bedtimeLeft by remember { mutableFloatStateOf(1f) } // 1 = just started, 0 = time is up
    LaunchedEffect(bedtimeEnd) {
        val end = bedtimeEnd ?: return@LaunchedEffect
        val total = (end - System.currentTimeMillis()).coerceAtLeast(1L).toFloat()
        while (true) {
            val left = end - System.currentTimeMillis()
            bedtimeLeft = (left / total).coerceIn(0f, 1f)
            if (left <= 0) break
            kotlinx.coroutines.delay(2_000)
        }
        AmbientSound.stop()
    }
    // «Дочитать главу»: once the next chapter begins (or the book ends) the screen fades out over a minute
    var sleepChapter by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(sleepChapter) {
        val target = sleepChapter ?: return@LaunchedEffect
        snapshotFlow { ctl.block }.first { it >= target }
        sleepChapter = null
        bedtimeEnd = System.currentTimeMillis() + 60_000L
    }
    // only this book's bookmarks and quotes: the library changes on every page (the place is saved), the reader must not redraw for that
    val marks by produceState(library.entry(id).let { it?.bookmarks.orEmpty() to it?.highlights.orEmpty() }, id) {
        library.books.map { l -> l.firstOrNull { it.id == id }.let { it?.bookmarks.orEmpty() to it?.highlights.orEmpty() } }
            .distinctUntilChanged().collect { value = it }
    }
    val bookmarks = marks.first

    val wordsBefore = remember(book) {
        IntArray(book.blocks.size + 1).also { a -> book.blocks.forEachIndexed { i, b -> a[i + 1] = a[i] + countWords(b.text) } }
    }
    val chapterIndex by remember(book) { derivedStateOf { book.chapters.indexOfLast { it.startBlock <= ctl.block }.coerceAtLeast(0) } }
    // «ИИ читает со мной»: the AI reads on as each chapter is finished
    // a page turn you can feel (and, if chosen, hear); only when pages turn, not while scrolling
    LaunchedEffect(settings.mode, settings.turnHaptic, settings.turnSound) {
        if (settings.mode != ReadMode.PAGES || !(settings.turnHaptic || settings.turnSound)) return@LaunchedEffect
        snapshotFlow { ctl.block to ctl.char }.drop(1).collect { TurnFeel.turn(ctx, settings.turnHaptic, settings.turnSound) }
    }
    // foreign words the book translates in its footnotes go to «Слова» (once per book)
    LaunchedEffect(id) {
        val n = runCatching { io.github.galis228.materialereader.data.FootnoteWords.collect(ctx, id, book, book.title) }.getOrDefault(0)
        if (n > 0) android.widget.Toast.makeText(ctx, "Из сносок в словарь: ${n} ${if (n % 10 == 1 && n % 100 != 11) "слово" else if (n % 10 in 2..4 && n % 100 !in 12..14) "слова" else "слов"}", android.widget.Toast.LENGTH_SHORT).show()
    }
    LaunchedEffect(chapterIndex) {
        if (!ctx.getSharedPreferences("ai_seen", 0).getBoolean("auto_$id", false)) return@LaunchedEffect
        kotlinx.coroutines.delay(4000)
        io.github.galis228.materialereader.ai.IntelRepo.get(ctx).update(id, ctl.block + 1)
    }

    SystemBars(uiVisible, colors.isDark, settings.keepScreenOn && !(bedtimeEnd != null && bedtimeLeft <= 0f))

    // Personal reading speed: each step forward = words read / time spent on them
    val appCtx = LocalContext.current.applicationContext
    var wpm by remember { mutableFloatStateOf(ReadingSpeed.wpm(appCtx)) }
    var calibrated by remember { mutableStateOf(ReadingSpeed.calibrated(appCtx)) }
    LaunchedEffect(Unit) {
        var lastWords = -1; var lastTime = System.currentTimeMillis()
        snapshotFlow { ctl.block to ctl.char }.collect { (b, c) ->
            val blockLen = book.blocks.getOrNull(b)?.text?.length?.coerceAtLeast(1) ?: 1
            val inBlock = ((wordsBefore[(b + 1).coerceAtMost(book.blocks.size)] - wordsBefore[b.coerceAtMost(book.blocks.size)]) * c / blockLen)
            val words = wordsBefore[b.coerceIn(0, book.blocks.size)] + inBlock
            val now = System.currentTimeMillis()
            // in scroll mode small steps accumulate until there is a page's worth of words
            if (lastWords >= 0 && words > lastWords && words - lastWords < 15 && now - lastTime < 4 * 60_000L) return@collect
            if (lastWords >= 0 && words > lastWords && words - lastWords < 3000) io.github.galis228.materialereader.data.Stats.get(appCtx).addWords(words - lastWords)
            if (lastWords >= 0 && words > lastWords && !uiVisible && sheet == null) {
                if (ReadingSpeed.record(appCtx, words - lastWords, now - lastTime)) {
                    wpm = ReadingSpeed.wpm(appCtx); calibrated = ReadingSpeed.calibrated(appCtx)
                }
            }
            lastWords = words; lastTime = now
        }
    }

    // Persist position (debounced) and count reading time
    var scrollOffset by remember { mutableIntStateOf(startOffset) }
    LaunchedEffect(Unit) {
        var lastSave = System.currentTimeMillis()
        snapshotFlow { Triple(ctl.block, ctl.char, scrollOffset) }.debounce(400).collect { (b, c, off) ->
            val now = System.currentTimeMillis()
            library.updatePosition(id, b, off, c, (now - lastSave).coerceAtMost(5 * 60_000L))
            io.github.galis228.materialereader.data.ChapterTime.add(ctx, id, book.chapters.indexOfLast { it.startBlock <= b }, (now - lastSave).coerceAtMost(5 * 60_000L))
            lastSave = now
        }
    }
    DisposableEffect(Unit) {
        // leaving the book: save the place and let its decoded pictures go
        onDispose { library.savePositionSoon(id, ctl.block, scrollOffset, ctl.char); BookImages.clear() }
    }
    // Save right away when the app goes to the background: the system may kill it before the debounce fires
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) library.savePositionSoon(id, ctl.block, scrollOffset, ctl.char)
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }


    BackHandler(enabled = sheet != null) { sheet = null }

    val hits = remember { BlockHits() }
    val highlights = marks.second
    val hlMap = remember(highlights) { highlights.groupBy { it.block } }
    // Long press on a word: select it (the selection can be stretched in the sheet)
    var selection by remember { mutableStateOf<IntRange?>(null) }
    // the selection lives on the page: marked in the text, with handles and a small bar; «…» opens the full menu
    var pageSel by remember { mutableStateOf<PageSel?>(null) }
    val longPressView = LocalView.current
    val onLongPress: (Offset) -> Unit = { p ->
        if (!settings.simpleMode) hits.hitAt(p)?.let { h ->
            val text = book.blocks.getOrNull(h.block)?.text.orEmpty()
            val k = h.charAt(p)
            if (text.isNotBlank() && k != null) {
                val w = wordAt(text, k)
                paragraph = h.block
                pageSel = PageSel(h.block, w.first, (w.last + 1).coerceAtMost(text.length))
                uiVisible = false
                runCatching { longPressView.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS) }
            }
        }
    }

    // Tap on a footnote mark: show the note instead of turning the page
    var footnote by remember { mutableStateOf<Footnote?>(null) }
    var footnoteContext by remember { mutableStateOf("") }
    /** Where the footnote mark is on the screen: the note opens as a bubble right there. */
    var footnoteBox by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var footnoteForeign by remember { mutableStateOf<Triple<String, String, String>?>(null) }
    // Turning the page closes an open footnote
    val pagedNow = rememberUpdatedState(settings.mode == ReadMode.PAGES)
    LaunchedEffect(Unit) { snapshotFlow { ctl.block to ctl.char }.drop(1).collect { footnote = null; if (pagedNow.value) pageSel = null } }
    var returnTo by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Jump history: back and forward through places visited, like a browser
    val backStack = remember { androidx.compose.runtime.mutableStateListOf<Pair<Int, Int>>() }
    val fwdStack = remember { androidx.compose.runtime.mutableStateListOf<Pair<Int, Int>>() }
    fun go(b: Int, c: Int) {
        if (b == ctl.block && c == ctl.char) return
        backStack.add(ctl.block to ctl.char); if (backStack.size > 50) backStack.removeAt(0)
        fwdStack.clear(); ctl.jumpTo(b, c)
    }
    fun goBack() { backStack.removeLastOrNull()?.let { fwdStack.add(ctl.block to ctl.char); ctl.jumpTo(it.first, it.second) } }
    fun goForward() { fwdStack.removeLastOrNull()?.let { backStack.add(ctl.block to ctl.char); ctl.jumpTo(it.first, it.second) } }
    var imageView by remember { mutableStateOf<Int?>(null) }
    var tableView by remember { mutableStateOf<String?>(null) }

    fun toggleBookmark() {
        scope.launch {
            val existing = bookmarks.firstOrNull { it.block == ctl.block && abs(it.charPos - ctl.char) < 400 }
            if (existing != null) library.removeBookmark(id, existing.createdAt)
            else {
                val t = book.blocks.getOrNull(ctl.block)?.text.orEmpty()
                val snippet = t.substring(ctl.char.coerceIn(0, t.length)).take(140)
                library.addBookmark(id, Bookmark(ctl.block, ctl.char, snippet,
                    book.chapters.getOrNull(chapterIndex)?.title.orEmpty(), System.currentTimeMillis()))
            }
        }
    }
    fun act(a: TapAction) {
        when (a) {
            TapAction.NONE -> {}
            TapAction.NEXT -> ctl.turn(1)
            TapAction.PREV -> ctl.turn(-1)
            TapAction.MENU -> uiVisible = !uiVisible
            TapAction.BOOKMARK -> toggleBookmark()
            TapAction.AI -> { aiPreset = null; aiAsk = null; sheet = Sheet.AI }
            TapAction.SEARCH -> sheet = Sheet.SEARCH
            TapAction.CONTENTS -> sheet = Sheet.TOC
            TapAction.NIGHT -> onSettings(settings.copy(theme = if (colors.isDark) ReaderTheme.PAPER else ReaderTheme.NIGHT))
            TapAction.BACK_IN_HISTORY -> goBack()
        }
    }
    /** A tap at a point given as fractions of the screen: the zone grid decides what happens. */
    val onTap: (Offset) -> Unit = { f ->
        when {
            ctl.autoScroll -> ctl.autoScroll = false
            uiVisible -> uiVisible = false
            settings.oneHand && f.x < 0.22f -> ctl.turn(-1)
            settings.oneHand && f.x < 0.45f -> uiVisible = true
            settings.oneHand -> ctl.turn(1)
            else -> {
                val col = (f.x * 3).toInt().coerceIn(0, 2); val row = (f.y * 3).toInt().coerceIn(0, 2)
                val a = settings.tapZones.getOrElse(row * 3 + col) { TapAction.MENU }
                act(if (!settings.tapToTurn && (a == TapAction.NEXT || a == TapAction.PREV)) TapAction.MENU else a)
            }
        }
    }
    val slop = with(LocalDensity.current) { 22.dp.toPx() }
    fun openFootnote(block: Int, ref: NoteRef): Boolean {
        val text = book.blocks.getOrNull(block)?.text.orEmpty()
        footnote = findFootnote(book, block, ref)
        io.github.galis228.materialereader.data.Stats.get(appCtx).bump("footnote")
        footnoteContext = sentenceAround(text, ref.start until ref.end.coerceAtLeast(ref.start + 1))
        footnoteBox = hits.piecesOf(block).firstNotNullOfOrNull { h -> h.boxOf(ref.start, ref.end)?.translate(h.rect.topLeft) }
        footnoteForeign = footnote?.text?.let { t ->
            io.github.galis228.materialereader.data.FootnoteWords.phraseBefore(text, ref.start)?.let { w ->
                io.github.galis228.materialereader.data.FootnoteWords.parseNote(t, w)?.let { (tr, lang) -> Triple(w, tr, lang) }
            }
        }
        return true
    }
    val tapAt: (Offset) -> Boolean = tap@{ p ->
        if (footnote != null) { footnote = null; return@tap true } // a tap on the page closes the note panel
        if (pageSel != null) { pageSel = null; return@tap true } // and a tap off the selection drops it
        if (uiVisible || sheet != null) return@tap false
        // Footnote marks are tiny: take the closest one within reach of the finger, even if the tap
        // landed between lines or just outside the paragraph.
        var bestRef: Pair<Hit, NoteRef>? = null; var bestD = Float.MAX_VALUE
        for (hh in hits.visible()) {
            val bb = book.blocks.getOrNull(hh.block) ?: continue
            for (r in bb.allRefs) {
                val box = hh.boxOf(r.start, r.end)?.translate(hh.rect.topLeft) ?: continue
                val dx = maxOf(box.left - p.x, 0f, p.x - box.right); val dy = maxOf(box.top - p.y, 0f, p.y - box.bottom)
                val d = kotlin.math.sqrt(dx * dx + dy * dy)
                if (d < slop && d < bestD) { bestD = d; bestRef = hh to r }
            }
        }
        bestRef?.let { (hh, ref) -> return@tap openFootnote(hh.block, ref) }
        val h = hits.hitAt(p) ?: return@tap false
        val blk = book.blocks.getOrNull(h.block) ?: return@tap false
        if (blk.kind == Block.Kind.IMAGE) { imageView = h.block; return@tap true }
        if (blk.kind == Block.Kind.TABLE) { tableView = blk.text; return@tap true }
        fun near(a: Int, b: Int) = h.boxOf(a, b)?.let { r -> androidx.compose.ui.geometry.Rect(r.left - slop, r.top - slop, r.right + slop, r.bottom + slop).contains(p) } == true
        blk.links.firstOrNull { near(it.start, it.end) }?.let { l ->
            val target = book.anchors[l.target] ?: book.anchors[l.target.substringBefore('#')] ?: return@let
            returnTo = ctl.block to ctl.char
            go(target, 0)
            return@tap true
        }
        val ref = blk.allRefs.firstOrNull { r -> near(r.start, r.end) } ?: return@tap false
        openFootnote(h.block, ref)
    }

    // ---- the reading ruler: where it stands, and what moves it ----
    val rulerCfg = remember(settings.ruler) { RulerCfg.of(settings.ruler) }
    // where the ruler stands is kept apart from the reading settings: changing those re-lays the whole book
    val rulerPrefs = remember { ctx.getSharedPreferences("ruler_saved", 0) }
    var rulerPos by remember { mutableFloatStateOf(rulerPrefs.getFloat("pos", rulerCfg.pos)) }
    val rulerLineH = with(LocalDensity.current) { (settings.fontSize * settings.lineHeight).sp.toPx() }
    fun commitRuler(p: Float) {
        rulerPos = p.coerceIn(.03f, .97f)
        rulerPrefs.edit().putFloat("pos", rulerPos).apply()
    }
    /** The band's centre for the line nearest to [y] (pixels); the lines on screen come from the page's text. */
    fun rulerAtLine(y: Float): Float? {
        val cs = lineCenters(hits, rootH); if (cs.isEmpty()) return null
        val first = y - (rulerCfg.lines - 1) * rulerLineH / 2f
        val line = cs.minByOrNull { kotlin.math.abs(it - first) } ?: return null
        return rulerCenter(line, rulerCfg.lines, rulerLineH) / rootH
    }
    fun rulerToEdge(top: Boolean) {
        val cs = lineCenters(hits, rootH); if (cs.isEmpty()) return
        val line = if (top) cs.first() else cs.getOrElse(cs.size - rulerCfg.lines) { cs.last() }
        commitRuler(rulerCenter(line, rulerCfg.lines, rulerLineH) / rootH)
    }
    /** A volume key with the ruler on: one line on, and the page turns after the last one. False = not the ruler's. */
    fun rulerVolume(dir: Int): Boolean {
        if (!rulerCfg.on || !rulerCfg.vol || sheet != null || rootH <= 1f) return false
        val cs = lineCenters(hits, rootH)
        val first = rulerPos * rootH - (rulerCfg.lines - 1) * rulerLineH / 2f
        val next = if (dir > 0) cs.firstOrNull { it > first + 4f } else cs.lastOrNull { it < first - 4f }
        val fits = next != null && (dir < 0 || rulerCenter(next, rulerCfg.lines, rulerLineH) + rulerLineH * rulerCfg.lines / 2f <= rootH)
        if (next != null && fits) { commitRuler(rulerCenter(next, rulerCfg.lines, rulerLineH) / rootH); return true }
        ctl.turn(dir)
        scope.launch { kotlinx.coroutines.delay(450); rulerToEdge(top = dir > 0) }
        return true
    }
    // ---- paragraph focus: the paragraph being read stays bright, the rest of the page fades ----
    var focusBlock by remember { mutableStateOf<Int?>(null) }
    var focusFromEnd by remember { mutableStateOf(false) }
    var focusTick by remember { mutableIntStateOf(0) } // the text's places on screen aren't state: redraw once they are known
    fun textOnScreen(): List<Int> = hits.visible()
        .filter { h -> book.blocks.getOrNull(h.block)?.kind in FOCUS_KINDS && h.rect.bottom > 0f && h.rect.top < rootH }
        .sortedBy { it.rect.top }.map { it.block }.distinct()
    LaunchedEffect(settings.focusPara, settings.mode) {
        if (!settings.focusPara) { focusBlock = null; return@LaunchedEffect }
        snapshotFlow { Triple(ctl.block, ctl.char, scrollOffset) }.collectLatest {
            if (settings.mode == ReadMode.SCROLL) {
                kotlinx.coroutines.delay(150)
                // in a scroll the paragraph at about a third of the screen is the one being read
                val line = rootH * 0.35f
                focusBlock = hits.visible().filter { h -> book.blocks.getOrNull(h.block)?.kind in FOCUS_KINDS }
                    .minByOrNull { h -> if (line in h.rect.top..h.rect.bottom) 0f else minOf(abs(h.rect.top - line), abs(h.rect.bottom - line)) }?.block
            } else {
                kotlinx.coroutines.delay(380)
                val vis = textOnScreen()
                focusBlock = if (focusFromEnd) vis.lastOrNull() else vis.firstOrNull()
                focusFromEnd = false
            }
            focusTick++
        }
    }
    /** A volume key with paragraph focus on: the next paragraph, and the next page after the last one. */
    fun focusStep(dir: Int): Boolean {
        if (!settings.focusPara || settings.mode != ReadMode.PAGES || sheet != null) return false
        val vis = textOnScreen()
        val i = vis.indexOf(focusBlock)
        if (i >= 0 && i + dir in vis.indices) { focusBlock = vis[i + dir]; focusTick++; return true }
        focusFromEnd = dir < 0
        ctl.turn(dir)
        return true
    }
    // ---- «где я остановился»: the line reading stopped at is marked for a few seconds after opening ----
    var resumeAt by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var resumeShown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!settings.resumeMark || (startBlock == 0 && startChar == 0 && startOffset == 0)) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val piece = hits.piecesOf(startBlock).filter { it.layout != null }.minByOrNull { abs(it.startChar - startChar) } ?: return@LaunchedEffect
        val at = (startChar - piece.startChar).coerceAtLeast(0)
        val box = piece.boxOf(piece.startChar + at, piece.startChar + at + 1)?.translate(piece.rect.topLeft) ?: return@LaunchedEffect
        // scrolled into the paragraph: the first line still on screen
        val top = if (box.top < 0f) piece.rect.top + ((-piece.rect.top) / box.height).toInt().plus(1) * box.height else box.top
        if (top > rootH - box.height) return@LaunchedEffect
        resumeAt = androidx.compose.ui.geometry.Rect(piece.rect.left, top, piece.rect.right, top + box.height)
        resumeShown = true
        kotlinx.coroutines.delay(5_000)
        resumeShown = false
    }
    LaunchedEffect(Unit) { snapshotFlow { ctl.block to ctl.char }.drop(1).collect { if (ctl.block != startBlock || abs(ctl.char - startChar) > 0) resumeShown = false } }
    // ---- a finger along the edge: left for brightness, right for the warm filter ----
    var edgeBright by remember { mutableStateOf<Float?>(null) }
    var edgeWarm by remember { mutableStateOf<Float?>(null) }
    val volOn = settings.volumeKeys || (rulerCfg.on && rulerCfg.vol)
    DisposableEffect(volOn) {
        VolumeKeys.enabled = volOn
        onDispose { VolumeKeys.enabled = false }
    }
    val onVolume = rememberUpdatedState<(Int) -> Unit> { dir -> if (!rulerVolume(dir) && !focusStep(dir)) ctl.turn(dir) }
    LaunchedEffect(Unit) { VolumeKeys.events.collect { onVolume.value(it) } }
    // a new page: the ruler goes back to its first line
    val toTop = rememberUpdatedState { if (rulerCfg.on && rulerCfg.top && settings.mode == ReadMode.PAGES) rulerToEdge(top = true) }
    LaunchedEffect(Unit) { snapshotFlow { ctl.block to ctl.char }.drop(1).collect { kotlinx.coroutines.delay(350); toTop.value() } }
    // a double tap on a line puts the ruler there; otherwise the double tap does what's set
    val dblAction = rememberUpdatedState<((Offset) -> Unit)?>(when {
        rulerCfg.on -> { p -> rulerAtLine(p.y)?.let { commitRuler(it) } }
        settings.focusPara -> { p -> hits.hitAt(p)?.block?.takeIf { book.blocks.getOrNull(it)?.kind in FOCUS_KINDS }?.let { focusBlock = it; focusTick++ } }
        settings.doubleTap == TapAction.NONE -> null
        else -> { _ -> act(settings.doubleTap) }
    })
    val dblStable = remember { { p: Offset -> dblAction.value?.invoke(p); Unit } }
    val onDoubleTap: ((Offset) -> Unit)? = if (dblAction.value == null) null else dblStable
    // auto page turning in page mode, at the chosen lines per minute
    LaunchedEffect(ctl.autoScroll, settings.mode, settings.autoScrollLpm) {
        if (!ctl.autoScroll || settings.mode != ReadMode.PAGES) return@LaunchedEffect
        while (ctl.autoScroll) {
            val lines = (rootH / rulerLineH.coerceAtLeast(1f) * 0.85f).coerceAtLeast(4f)
            kotlinx.coroutines.delay((lines / settings.autoScrollLpm.coerceAtLeast(1f) * 60_000f).toLong().coerceIn(3_000L, 600_000L))
            if (!ctl.autoScroll) break
            val before = ctl.block to ctl.char
            ctl.turn(1)
            kotlinx.coroutines.delay(600)
            if (before == (ctl.block to ctl.char)) ctl.autoScroll = false // the end of the book
        }
    }

    // Reader brightness (null = follow the system)
    val view = LocalView.current
    val brightNow = edgeBright ?: settings.brightness
    LaunchedEffect(brightNow) {
        val window = (view.context as Activity).window
        val lp = window.attributes
        lp.screenBrightness = if (brightNow < 0f) android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            else brightNow.coerceIn(0.01f, 1f)
        window.attributes = lp
    }
    DisposableEffect(Unit) {
        val window = (view.context as Activity).window
        onDispose {
            val l = window.attributes; l.screenBrightness = android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE; window.attributes = l
        }
    }

    var pinchSize by remember { mutableStateOf<Float?>(null) }
    val twoFingerSwipes = settings.twoFingerUp != TapAction.NONE || settings.twoFingerDown != TapAction.NONE
    Box(Modifier.fillMaxSize().background(colors.bg).onSizeChanged { rootW = it.width.toFloat().coerceAtLeast(1f); rootH = it.height.toFloat().coerceAtLeast(1f) }.twoFingers(
        swipes = twoFingerSwipes,
        onPinch = { r -> pinchSize = (settings.fontSize * r).coerceIn(12f, 40f) },
        onPinchEnd = { r -> pinchSize = null; onSettings(settings.copy(fontSize = (settings.fontSize * r).roundToInt().toFloat().coerceIn(12f, 40f))) },
        onSwipe = { up -> act(if (up) settings.twoFingerUp else settings.twoFingerDown) },
    ).edgeSwipe(settings.edgeSwipe && !settings.simpleMode && sheet == null && pageSel == null && !touchExploration(ctx),
        onStart = { left ->
            if (left) edgeBright = settings.brightness.takeIf { it >= 0f } ?: systemBrightness(ctx)
            else edgeWarm = settings.warmth
        },
        onDrag = { left, d ->
            if (left) edgeBright = ((edgeBright ?: 0.5f) + d * 1.3f).coerceIn(0.01f, 1f)
            else edgeWarm = ((edgeWarm ?: 0f) + d * 1.3f).coerceIn(0f, 1f)
        },
        onEnd = { left ->
            if (left) edgeBright?.let { onSettings(settings.copy(brightness = it)) } else edgeWarm?.let { onSettings(settings.copy(warmth = if (it < 0.02f) 0f else it)) }
            scope.launch { kotlinx.coroutines.delay(600); edgeBright = null; edgeWarm = null }
        })) {
        CompositionLocalProvider(LocalBlockHits provides hits, LocalHighlights provides hlMap, LocalPageDark provides colors.isDark,
            LocalPageAccent provides colors.accent, LocalTapAt provides tapAt, LocalBionic provides settings.bionic,
            LocalDropCap provides settings.dropCap, LocalBookForCaps provides book, LocalDoubleTap provides onDoubleTap,
            LocalNoteColor provides footnoteColor(settings.noteColor, colors.isDark)) {
            when (settings.mode) {
                ReadMode.SCROLL -> ScrollContent(book, settings, colors, ctl, startOffset, onTap, onLongPress) { scrollOffset = it }
                ReadMode.PAGES -> PagedContent(book, settings, colors, ctl, onTap, onLongPress, id)
            }
        }
        if (settings.focusPara && sheet == null) {
            val fb = focusBlock
            Canvas(Modifier.fillMaxSize()) {
                focusTick; scrollOffset; ctl.char // redraw when the page or the scroll moves
                val pad = 6.dp.toPx(); val r = 8.dp.toPx()
                val path = androidx.compose.ui.graphics.Path().apply {
                    fb?.let { hits.piecesOf(it) }.orEmpty().forEach { h ->
                        addRoundRect(androidx.compose.ui.geometry.RoundRect(h.rect.inflate(pad), androidx.compose.ui.geometry.CornerRadius(r)))
                    }
                }
                clipPath(path, androidx.compose.ui.graphics.ClipOp.Difference) {
                    drawRect(colors.bg.copy(alpha = 0.62f))
                }
            }
        }
        val warmNow = edgeWarm ?: settings.warmth
        if (warmNow > 0.01f) Box(Modifier.fillMaxSize().background(Color(0xFFFF8F00).copy(alpha = warmNow * 0.28f)))
        resumeAt?.let { r ->
            AnimatedVisibility(resumeShown && !uiVisible, enter = fadeIn(), exit = fadeOut(tween(900))) {
                ResumeMark(r, colors)
            }
        }
        if (edgeBright != null || edgeWarm != null) androidx.compose.material3.Surface(
            shape = RoundedCornerShape(20.dp), color = colors.panel, contentColor = colors.text, shadowElevation = 6.dp,
            modifier = Modifier.align(Alignment.Center),
        ) {
            Text(edgeBright?.let { "☀  Яркость ${(it * 100).roundToInt()}%" } ?: "🔥  Тёплый фильтр ${((edgeWarm ?: 0f) * 100).roundToInt()}%",
                Modifier.padding(horizontal = 22.dp, vertical = 12.dp), fontSize = 16.sp)
        }
        pinchSize?.let { sz ->
            androidx.compose.material3.Surface(shape = RoundedCornerShape(20.dp), color = colors.panel, contentColor = colors.text, shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.Center)) {
                Text("Аа  ${sz.roundToInt()}", Modifier.padding(horizontal = 22.dp, vertical = 12.dp), fontSize = sz.sp)
            }
        }
        if (bedtimeEnd != null) {
            val k = 1f - bedtimeLeft
            Box(Modifier.fillMaxSize().background(Color(0xFFFF8F00).copy(alpha = 0.10f + 0.18f * k)))
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = (k * k * 0.85f).coerceAtMost(0.85f))))
            if (bedtimeLeft <= 0f) Box(
                Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) { detectTapGestures { bedtimeEnd = null } },
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Спокойной ночи", color = Color(0xFF6E6A62), fontSize = 20.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Место в книге сохранено. Коснись, чтобы читать дальше", color = Color(0xFF4A4740), fontSize = 13.sp)
                }
            }
        }
        if (ctl.autoScroll) androidx.compose.material3.Surface(
            onClick = { ctl.autoScroll = false },
            shape = RoundedCornerShape(24.dp), color = colors.panel, contentColor = colors.text, shadowElevation = 4.dp,
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(16.dp),
        ) { Text("❚❚  Автопрокрутка", Modifier.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp) }
        returnTo?.let { (rb, rc) ->
            androidx.compose.material3.Surface(
                onClick = { returnTo = null; go(rb, rc) },
                shape = RoundedCornerShape(24.dp), color = colors.panel, contentColor = colors.text, shadowElevation = 6.dp,
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 36.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("↩ Вернуться к чтению", fontSize = 14.sp)
                    IconButton(onClick = { returnTo = null }, modifier = Modifier.size(32.dp)) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Clear, "Остаться здесь", Modifier.size(18.dp))
                    }
                }
            }
        }

        // back after a break: offer a reminder of what happened, for a few seconds
        AnimatedVisibility(recapPlaque && !uiVisible && sheet == null, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
            androidx.compose.material3.Surface(
                onClick = {
                    recapPlaque = false
                    scope.launch {
                        val hasRecaps = runCatching { io.github.galis228.materialereader.ai.IntelRepo.get(ctx).snapshot(id, series = false).recaps.isNotEmpty() }.getOrDefault(false)
                        if (hasRecaps) onAiTool("recap", null, null, null) else { aiPreset = null; aiAsk = null; aiRecap = true; sheet = Sheet.AI }
                    }
                },
                shape = RoundedCornerShape(24.dp), color = colors.panel, contentColor = colors.text, shadowElevation = 6.dp,
                modifier = Modifier.statusBarsPadding().padding(top = 12.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.History, null, Modifier.size(18.dp))
                    Text("  Напомнить, что было?", fontSize = 14.sp)
                    IconButton(onClick = { recapPlaque = false }, modifier = Modifier.size(32.dp)) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Clear, "Не надо", Modifier.size(18.dp))
                    }
                }
            }
        }

        // the selection on the page, its handles and its bar
        pageSel?.takeIf { sheet == null }?.let { ps ->
            val bt = book.blocks.getOrNull(ps.block)?.text.orEmpty()
            PageSelectionLayer(ps, hits, bt, colors, scrollOffset, id, book.title, hlMap[ps.block].orEmpty(),
                onChange = { pageSel = it },
                onHighlight = { col ->
                    scope.launch {
                        hlMap[ps.block].orEmpty().filter { it.whole || (it.start < ps.end && ps.start < it.end) }.forEach { library.removeHighlight(id, it.createdAt) }
                        library.putHighlight(id, io.github.galis228.materialereader.data.Highlight(ps.block, col, "", System.currentTimeMillis(), ps.start, ps.end))
                    }
                    pageSel = null
                },
                onRemoveHighlight = {
                    scope.launch { removeHighlightsWithUndo(library, id, hlMap[ps.block].orEmpty().filter { it.whole || (it.start < ps.end && ps.start < it.end) }) }
                    pageSel = null
                },
                onMore = { paragraph = ps.block; selection = ps.start until ps.end; pageSel = null; sheet = Sheet.SELECT },
                onClose = { pageSel = null })
        }
        BackHandler(enabled = pageSel != null) { pageSel = null }
        // the end of the book: the next volume of the series, or «is there a sequel?»
        val atEnd = book.blocks.size > 20 && ctl.block >= book.blocks.size - 2 && ctl.sliderValue >= ctl.sliderMax * 0.97f
        val endPrefs = remember { ctx.getSharedPreferences("end_of_book", 0) }
        var endClosed by remember(id) { mutableStateOf(endPrefs.getBoolean(id, false)) }
        AnimatedVisibility(atEnd && !endClosed && !uiVisible && sheet == null && footnote == null, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            ReaderMenuTheme(colors.isDark) {
                EndOfBookCard(id, onOpenBook) { endClosed = true; endPrefs.edit().putBoolean(id, true).apply() }
            }
        }
        // reading ruler over the text, under the panels
        if (rulerCfg.on && sheet == null) {
            ReadingRulerOverlay(rulerCfg, rulerLineH, colors.isDark, rulerPos,
                onPos = { rulerPos = it },
                onCommit = { p -> commitRuler(rulerAtLine(p * rootH) ?: p) },
                onTap = { p -> if (!tapAt(p)) onTap(Offset(p.x / rootW, p.y / rootH)) },
                onLongPress = { p -> onLongPress(p) },
                onSwipe = { d -> if (settings.mode == ReadMode.PAGES) ctl.turn(d) })
        }
        // the note opens as a bubble next to its mark (below it, or above when the mark is low on the screen)
        val fBox = footnoteBox
        if (fBox != null) FootnoteBubble(footnote != null && !uiVisible, fBox, colors) {
            var shown by remember { mutableStateOf<Footnote?>(null) }
            footnote?.let { shown = it }
            shown?.let { n ->
                FootnotePanel(n, footnoteContext, book.title, colors, id, ctl.block,
                    onGo = { b -> returnTo = ctl.block to ctl.char; footnote = null; go(b, 0) },
                    onDismiss = { footnote = null }, foreign = footnoteForeign, bubble = true)
            }
        } else AnimatedVisibility(footnote != null && !uiVisible, Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            var shown by remember { mutableStateOf<Footnote?>(null) }
            footnote?.let { shown = it } // keep the content while the panel slides away
            shown?.let { n ->
                FootnotePanel(n, footnoteContext, book.title, colors, id, ctl.block,
                    onGo = { b -> returnTo = ctl.block to ctl.char; footnote = null; go(b, 0) },
                    onDismiss = { footnote = null }, foreign = footnoteForeign)
            }
        }
        BackHandler(enabled = footnote != null) { footnote = null }
        imageView?.let { i -> book.blocks.getOrNull(i)?.let { b -> ImageViewer(book, b.src, b.text) { imageView = null } } }
        tableView?.let { t -> TableViewer(t) { tableView = null } }

        if (!uiVisible && settings.mode == ReadMode.SCROLL) {
            val p = if (ctl.sliderMax <= 0f) 1f else (ctl.sliderValue / ctl.sliderMax).coerceIn(0f, 1f)
            Box(Modifier.align(Alignment.BottomStart).fillMaxWidth(p).height(2.dp).background(colors.accent.copy(alpha = 0.5f)))
        }

        val marked = bookmarks.any { it.block == ctl.block && abs(it.charPos - ctl.char) < 400 }
        val menuActs = MenuActs(
            autoOn = ctl.autoScroll, onAuto = { if (ctl.autoScroll) ctl.autoScroll = false else { uiVisible = false; ctl.autoScroll = true } },
            sleepOn = bedtimeEnd != null || sleepChapter != null, onSleep = {
                uiVisible = false
                if (bedtimeEnd != null || sleepChapter != null) { bedtimeEnd = null; sleepChapter = null }
                else bedtimeEnd = System.currentTimeMillis() + settings.bedtimeMinutes * 60_000L
            },
            sleepChapterOn = sleepChapter != null, onSleepChapter = {
                uiVisible = false
                sleepChapter = book.chapters.firstOrNull { it.startBlock > ctl.block }?.startBlock ?: book.blocks.lastIndex
            },
            perBook = perBook, onPerBook = onPerBook,
        )
        if (settings.simpleMode) {
        AnimatedVisibility(uiVisible, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                TopPanel(
                    book.title, book.chapters.getOrNull(chapterIndex)?.title.orEmpty(), colors, marked, onBack, simple = settings.simpleMode,
                    onSearch = { uiVisible = false; sheet = Sheet.SEARCH },
                    onBookmark = { toggleBookmark() },
                )
            }
            AnimatedVisibility(uiVisible, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                val nextStart = book.chapters.getOrNull(chapterIndex + 1)?.startBlock ?: book.blocks.size
                val leftWords = wordsBefore[nextStart] - wordsBefore[ctl.block.coerceIn(0, book.blocks.size)]
                BottomPanel(
                    book, ctl, colors, minutesLeft = (leftWords.toFloat() / wpm).roundToInt(), personal = calibrated,
                    onText = { sheet = Sheet.TEXT; uiVisible = false }, onToc = { sheet = Sheet.TOC },
                    onAi = { aiPreset = null; aiAsk = null; sheet = Sheet.AI },
                    simple = settings.simpleMode,
                    bedtimeOn = bedtimeEnd != null,
                    canBack = backStack.isNotEmpty(), canForward = fwdStack.isNotEmpty(),
                    onHistBack = { goBack() }, onHistForward = { goForward() },
                    onBeforeSlider = { backStack.add(ctl.block to ctl.char); fwdStack.clear() },
                    hideTotal = settings.noSpoilers,
                    onBedtime = {
                        uiVisible = false
                        bedtimeEnd = if (bedtimeEnd != null) null else System.currentTimeMillis() + settings.bedtimeMinutes * 60_000L
                    },
                    onAutoScroll = if (settings.mode == ReadMode.SCROLL) ({ uiVisible = false; ctl.autoScroll = true }) else null,
                    onFont = { d -> onSettings(settings.copy(fontSize = (settings.fontSize + d).coerceIn(14f, 40f))) },
                    onToggleNight = { onSettings(settings.copy(theme = if (colors.isDark) ReaderTheme.PAPER else ReaderTheme.NIGHT)) },
                )
            }
        } else {
            // the shade at the top and the floating capsule at the bottom
            AnimatedVisibility(uiVisible, Modifier.align(Alignment.TopCenter), enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
                val nextStart = book.chapters.getOrNull(chapterIndex + 1)?.startBlock ?: book.blocks.size
                val leftWords = wordsBefore[nextStart] - wordsBefore[ctl.block.coerceIn(0, book.blocks.size)]
                val mins = (leftWords.toFloat() / wpm).roundToInt()
                val chap = book.chapters.getOrNull(chapterIndex)?.title.orEmpty()
                val info = listOfNotNull(chap.takeIf { it.isNotBlank() },
                    "до конца главы " + (ctl.pagesToChapter?.let { "$it стр. · " } ?: "") + formatMinutes(mins) + if (calibrated) " (твой темп)" else "").joinToString(" · ")
                ReaderMenuTheme(colors.isDark) {
                    ReaderShade(
                        book.title, info, marked, settings, onSettings, ctl, settings.noSpoilers, menuActs,
                        canBack = backStack.isNotEmpty(), canForward = fwdStack.isNotEmpty(),
                        onHistBack = { goBack() }, onHistForward = { goForward() },
                        onBeforeSlider = { backStack.add(ctl.block to ctl.char); fwdStack.clear() },
                        expanded = shadeOpen, onExpanded = { shadeOpen = it; if (it) { capCard = null; capMore = false } },
                        pane = shadePane, onPane = { shadePane = it; if (it != null) { capCard = null; capMore = false } },
                        onBack = onBack, onSearch = { uiVisible = false; sheet = Sheet.SEARCH }, onBookmark = { toggleBookmark() },
                    )
                }
            }
            AnimatedVisibility(uiVisible, Modifier.align(Alignment.BottomCenter), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
                ReaderMenuTheme(colors.isDark) {
                    ReaderCapsule(
                        settings, onSettings, menuActs, colors.isDark,
                        card = capCard, onCard = { capCard = it; if (it != null) { shadePane = null; shadeOpen = false } },
                        more = capMore, onMore = { capMore = it; if (it) { shadePane = null; shadeOpen = false } },
                        onToc = { sheet = Sheet.TOC },
                        onAi = { aiPreset = null; aiAsk = null; sheet = Sheet.AI },
                        onSearch = { uiVisible = false; sheet = Sheet.SEARCH },
                        onNight = { onSettings(settings.copy(theme = if (colors.isDark) ReaderTheme.PAPER else ReaderTheme.NIGHT)) },
                    )
                }
            }
        }
    }

    when (sheet) {
        Sheet.TEXT -> TextSettingsSheet(settings, onSettings, perBook, onPerBook) { sheet = null }
        Sheet.TOC -> TocSheet(
            book, chapterIndex, bookmarks,
            onPick = { idx -> sheet = null; uiVisible = false; go(book.chapters[idx].startBlock, 0) },
            onPickBookmark = { m -> sheet = null; uiVisible = false; go(m.block, m.charPos) },
            onDeleteBookmark = { m -> scope.launch { library.removeBookmark(id, m.createdAt) } },
            highlights = highlights,
            onPickHighlight = { h -> sheet = null; uiVisible = false; go(h.block, 0) },
            noSpoilers = settings.noSpoilers,
            chapterTimes = remember { io.github.galis228.materialereader.data.ChapterTime.of(ctx, id) },
            wordsBefore = wordsBefore,
        ) { sheet = null }
        Sheet.SEARCH -> SearchSheet(book, searchQuery, onQuery = { searchQuery = it }, onPick = { h ->
            sheet = null; go(h.block, h.char)
        }) { sheet = null }
        Sheet.SELECT -> SelectionSheet(
            blockText = book.blocks.getOrNull(paragraph)?.text.orEmpty(), blockIndex = paragraph,
            initial = selection ?: 0..0, bookTitle = book.title, highlights = hlMap[paragraph].orEmpty(),
            onPut = { h -> scope.launch { library.putHighlight(id, h) } },
            onRemove = { c -> scope.launch { removeHighlightsWithUndo(library, id, highlights.filter { it.createdAt == c }) } },
            onAskAi = { text -> aiPreset = text; aiAsk = null; sheet = Sheet.AI },
            bookId = id,
            onLookup = { w ->
                // a character opens on the map, a place or term in the reference; otherwise ask the AI who or what it is
                scope.launch {
                    val i = runCatching { io.github.galis228.materialereader.ai.IntelRepo.get(ctx).snapshot(id) }.getOrNull()
                    val p = i?.person(w); val pl = i?.place(w); val e = i?.entry(w)
                    sheet = null
                    when {
                        p != null -> onAiTool("map", p.name, null, null)
                        pl != null -> onAiTool("places", pl.name, null, null)
                        e != null -> onAiTool("ref", e.name, null, null)
                        else -> { aiPreset = null; aiAsk = w; sheet = Sheet.AI }
                    }
                }
            },
        ) { if (sheet == Sheet.SELECT) sheet = null }
        Sheet.AI -> AiSheet(
            book, ctl.block, preset = aiPreset, ask = aiAsk, recapNow = aiRecap,
            onOpenSettings = { sheet = null; onAppSettings() },
            bookId = id, chapterTitle = book.chapters.getOrNull(chapterIndex)?.title.orEmpty(),
            onTool = { t, f -> sheet = null; val r = ctl.visibleBlocks(); if (t == "page") onAiTool(t, f, r.first, r.last + 1) else onAiTool(t, f, null, null) },
            onHub = { sheet = null; onAiHub() },
        ) { sheet = null; aiAsk = null; aiRecap = false }
        null -> {}
    }
}

private enum class Sheet { TEXT, TOC, AI, SEARCH, SELECT }

@Composable
fun SystemBars(visible: Boolean, dark: Boolean, keepScreenOn: Boolean) {
    val view = LocalView.current
    DisposableEffect(visible, dark) {
        val window = (view.context as Activity).window
        val c = WindowCompat.getInsetsController(window, view)
        c.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        c.isAppearanceLightStatusBars = !dark
        c.isAppearanceLightNavigationBars = !dark
        if (visible) c.show(WindowInsetsCompat.Type.systemBars()) else c.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { }
    }
    DisposableEffect(Unit) {
        onDispose {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(keepScreenOn) {
        view.keepScreenOn = keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
}

// ---------------- Scroll mode ----------------

@Composable
private fun ScrollContent(
    book: ParsedBook, s: ReaderSettings, c: PageColors, ctl: ReaderController, startOffset: Int,
    onTap: (Offset) -> Unit, onLongPress: (Offset) -> Unit, onOffset: (Int) -> Unit,
) {
    val list: LazyListState = rememberLazyListState(ctl.block, startOffset)
    val tapAt = LocalTapAt.current
    val dbl = LocalDoubleTap.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val total = (book.blocks.size - 1).coerceAtLeast(1)

    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, off) ->
            ctl.block = i; ctl.char = 0; ctl.sliderValue = i.toFloat(); onOffset(off)
        }
    }
    ctl.sliderMax = total.toFloat()
    ctl.pagesToChapter = null
    ctl.ticks = book.chapters.drop(1).map { it.startBlock.toFloat() / total }
    ctl.pageLabel = "${(ctl.sliderValue / total * 100).roundToInt()}%"
    ctl.jumpTo = { b, _ -> scope.launch { list.scrollToItem(b) } }
    ctl.jumpToSlider = { v -> scope.launch { list.scrollToItem(v.roundToInt()) } }
    ctl.visibleText = { list.layoutInfo.visibleItemsInfo.joinToString("\n") { book.blocks[it.index].text } }
    ctl.visibleBlocks = { list.layoutInfo.visibleItemsInfo.let { v -> if (v.isEmpty()) ctl.block until ctl.block + 1 else v.first().index until v.last().index + 1 } }
    ctl.turn = { dir ->
        scope.launch {
            val step = list.layoutInfo.viewportSize.height - with(density) { (s.fontSize * s.lineHeight * 1.5f).sp.toPx() }
            list.animateScrollBy(dir * step)
        }
    }

    val specs = rememberSpecs(s, c)
    val bars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues()
    // Auto-scroll: a steady glide at the chosen lines per minute, one frame at a time
    LaunchedEffect(ctl.autoScroll, s.autoScrollLpm, s.fontSize, s.lineHeight) {
        if (!ctl.autoScroll) return@LaunchedEffect
        val linePx = with(density) { (s.fontSize * s.lineHeight).sp.toPx() }
        val pxPerSec = linePx * s.autoScrollLpm / 60f
        var last = 0L
        var carry = 0f
        while (ctl.autoScroll) {
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) carry += pxPerSec * (now - last) / 1e9f
                last = now
            }
            if (carry >= 1f) {
                val step = carry.toInt().toFloat(); carry -= step
                if (list.scrollBy(step) < step * 0.5f) ctl.autoScroll = false // reached the end
            }
        }
    }
    val bilingual = s.bilingual
    LocalBlockHits.current?.active = -1
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().pointerInput(dbl != null) { detectTapGestures(onLongPress = { onLongPress(it) }, onDoubleTap = dbl) { if (!tapAt(it)) onTap(Offset(it.x / w, it.y / size.height)) } },
            contentPadding = PaddingValues(
                start = s.margin.dp, end = s.margin.dp,
                top = bars.calculateTopPadding() + 28.dp, bottom = bars.calculateBottomPadding() + 120.dp,
            ),
        ) {
            itemsIndexed(book.blocks, contentType = { _, b -> b.kind }) { i, b ->
                val spec = specs.getValue(b.kind)
                SliceText(b, i, spec, first = i == 0)
                if (bilingual && (b.kind == Block.Kind.PARAGRAPH || b.kind == Block.Kind.QUOTE) && b.text.length > 1)
                    TranslationLine(b.text, spec, c)
            }
        }
    }
}

@Composable
private fun rememberSpecs(s: ReaderSettings, c: PageColors): Map<Block.Kind, BlockSpec> {
    val density = LocalDensity.current
    return remember(s.fontSize, s.lineHeight, s.font.family(), s.justify, s.hyphenate, s.letterSpacing, s.hangPunct, s.chapterDecor, c, density) {
        Block.Kind.entries.associateWith { blockSpec(it, s, c.text, c.muted, density) }
    }
}

@Composable
private fun SliceText(block: Block, index: Int, spec: BlockSpec, first: Boolean) {
    val d = LocalDensity.current
    val hits = LocalBlockHits.current
    val hls = LocalHighlights.current[index].orEmpty()
    val dark = LocalPageDark.current
    val accent = LocalPageAccent.current
    val token = remember { Any() }
    var layout by remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    if (hits != null) DisposableEffect(token) { onDispose { hits.remove(token) } }
    val bionic = LocalBionic.current
    val cap = LocalDropCap.current && LocalBookForCaps.current?.let { isDropCap(it, index) } == true
    if (block.kind == Block.Kind.IMAGE) {
        val book = LocalBookForCaps.current ?: return
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val w = constraints.maxWidth
            val px = BookImages.size(book, block.src) ?: return@BoxWithConstraints
            val box = imageBox(px, w, (w * 1.6f).toInt())
            // decoded off the main thread; the place is kept meanwhile so the page doesn't jump
            val bmp by produceState(BookImages.peek(book, block.src, box.width), block.src, box.width) {
                if (value == null) value = withContext(Dispatchers.IO) { BookImages.bitmap(book, block.src, box.width) }
            }
            with(d) {
                val m = Modifier.align(Alignment.Center)
                    .padding(top = spec.topOnPage(first).toDp(), bottom = spec.bottom.toDp())
                    .size(box.width.toDp(), box.height.toDp())
                    .then(if (hits != null) Modifier.onGloballyPositioned { hits.put(token, index, it.boundsInRoot(), null, 0) } else Modifier)
                bmp?.let { androidx.compose.foundation.Image(it, block.text, m) } ?: Box(m)
            }
        }
        return
    }
    val noteColor = LocalNoteColor.current
    val decorMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val text = remember(block, hls, accent, dark, bionic, cap, noteColor) { styledSlice(block, 0, block.text.length, accent, hls, dark, bionic, cap, noteColor) }
    with(d) {
        Text(
            text, style = spec.forSlice(0, text), onTextLayout = { layout = it },
            modifier = Modifier.fillMaxWidth()
                .then(if (spec.decorH > 0f && block.kind == Block.Kind.HEADING) Modifier.drawWithContent {
                    drawContent()
                    drawChapterDecor(spec.decor, decorMeasurer, size.width / 2f, size.height - spec.bottom + 4f * density,
                        spec.decorH, spec.style.fontSize.value / 1.3f, spec.style.color)
                } else Modifier)
                .padding(
                    top = spec.topOnPage(first).toDp(), bottom = spec.bottom.toDp(),
                    start = spec.padStart.toDp(), end = spec.padEnd.toDp(),
                )
                .then(if (hits != null) Modifier.onGloballyPositioned { hits.put(token, index, it.boundsInRoot(), layout, 0) } else Modifier),
        )
    }
}

// ---------------- Page mode ----------------

private data class PageKey(
    val w: Int, val h: Int, val size: Float, val line: Float, val font: Any, val justify: Boolean, val hyph: Boolean, val bionic: Boolean, val cap: Boolean,
    val letter: Float = 0f, val hang: Boolean = false, val decor: io.github.galis228.materialereader.data.ChapterDecor = io.github.galis228.materialereader.data.ChapterDecor.NONE,
)

/** Last pagination, so reopening the same book with the same layout is instant. */
/** Low memory: forget the laid-out pages of the last book (they are rebuilt on open). */
fun clearPageCache() { PageCache.key = null; PageCache.pages = emptyList() }

private object PageCache {
    var key: Pair<ParsedBook, PageKey>? = null
    var pages: List<Page> = emptyList()
}

@Composable
private fun PagedContent(book: ParsedBook, s: ReaderSettings, c: PageColors, ctl: ReaderController, onTap: (Offset) -> Unit, onLongPress: (Offset) -> Unit, bookId: String = "") {
    val appCtx = LocalContext.current.applicationContext
    val density = LocalDensity.current
    val fontResolver = LocalFontFamilyResolver.current
    val layoutDir = LocalLayoutDirection.current
    val bars = WindowInsets.systemBarsIgnoringVisibility.asPaddingValues()
    val specs = rememberSpecs(s, c)
    val tapAt = LocalTapAt.current
    val dbl = LocalDoubleTap.current

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight
        val two = s.twoPages && landscape
        val gutter = 40.dp
        val topPad = bars.calculateTopPadding() + 24.dp
        val bottomPad = bars.calculateBottomPadding() + 36.dp
        val margin = s.margin.dp
        val areaW = maxWidth - margin * 2 - (if (landscape) 24.dp else 0.dp)
        val colW = if (two) (areaW - gutter) / 2 else areaW
        val colH = maxHeight - topPad - bottomPad
        val wPx = with(density) { colW.roundToPx() }
        val hPx = with(density) { colH.roundToPx() }
        val key = PageKey(wPx, hPx, s.fontSize, s.lineHeight, s.font.family(), s.justify, s.hyphenate, s.bionic, s.dropCap, s.letterSpacing, s.hangPunct, s.chapterDecor)

        var progress by remember { mutableFloatStateOf(0f) }
        val pages by produceState<List<Page>?>(PageCache.pages.takeIf { PageCache.key == book to key }, book, key) {
            if (PageCache.key == book to key) { value = PageCache.pages; return@produceState }
            value = null
            // laid out before with the same book, page and font: read from disk instead of measuring the whole book again
            val diskKey = if (bookId.isEmpty()) null else listOf(bookId, book.blocks.size, wPx, hPx, density.density, density.fontScale, s.fontSize, s.lineHeight,
                s.font.name, if (s.font == io.github.galis228.materialereader.data.ReaderFont.CUSTOM) customFontFile(appCtx).lastModified() else 0,
                s.justify, s.hyphenate, s.bionic, s.dropCap, s.letterSpacing, s.hangPunct, s.chapterDecor.name,
                io.github.galis228.materialereader.BuildConfig.VERSION_CODE, android.os.Build.FINGERPRINT).joinToString("|")
            if (diskKey != null) {
                val saved = withContext(Dispatchers.IO) { PageStore.load(appCtx, diskKey) }
                if (saved != null) { PageCache.key = book to key; PageCache.pages = saved; value = saved; return@produceState }
            }
            val measurer = TextMeasurer(fontResolver, density, layoutDir, cacheSize = 0)
            val paginator = Paginator(measurer, specs, wPx, hPx, s.bionic, { BookImages.size(book, it) }, s.dropCap)
            // The current chapter first, so the text shows up (and settings changes preview) right away
            val ch = book.chapters.indexOfLast { it.startBlock <= ctl.block }.coerceAtLeast(0)
            val from = book.chapters.getOrNull(ch)?.startBlock ?: 0
            val to = book.chapters.getOrNull(ch + 1)?.startBlock ?: book.blocks.size
            if (from > 0 || to < book.blocks.size) {
                value = withContext(Dispatchers.Default) { paginator.paginate(book, from, to) }
            }
            val result = withContext(Dispatchers.Default) {
                paginator.paginate(book) { progress = it }
            }
            PageCache.key = book to key; PageCache.pages = result
            value = result
            if (diskKey != null) withContext(Dispatchers.IO) { PageStore.save(appCtx, diskKey, result) }
        }

        val list = pages
        if (list == null || list.isEmpty()) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(progress = { progress }, color = c.accent)
                Spacer(Modifier.height(12.dp))
                Text("Раскладываю по страницам… ${(progress * 100).roundToInt()}%", color = c.muted, fontSize = 13.sp)
            }
            return@BoxWithConstraints
        }

        val per = if (two) 2 else 1
        val spreads = (list.size + per - 1) / per
        // Recomputed together with the pages (first the current chapter, then the whole book, after a font change or
        // rotation), so a page index from the old list is never read against the new one.
        var spread by remember(list, per) { mutableIntStateOf((list.indexOfPosition(ctl.block, ctl.char) / per).coerceIn(0, maxOf(0, spreads - 1))) }
        val scope = rememberCoroutineScope()
        val anim = rememberUpdatedState(s.anim)
        var curlTurn by remember { mutableStateOf<(Int) -> Unit>({}) }

        LaunchedEffect(list, per) {
            snapshotFlow { spread }.collect { sp ->
                val p = list[(sp * per).coerceAtMost(list.lastIndex)]
                ctl.block = p.firstBlock; ctl.char = p.firstChar
                ctl.sliderValue = sp.toFloat()
            }
        }
        val chapterPages = remember(list, per) { book.chapters.drop(1).map { list.indexOfPosition(it.startBlock, 0) / per } }
        ctl.sliderMax = (spreads - 1).coerceAtLeast(1).toFloat()
        ctl.ticks = if (s.noSpoilers) emptyList() else chapterPages.map { it.toFloat() / ctl.sliderMax }
        ctl.pageLabel = "стр. ${spread * per + 1} из ${list.size}"
        val nextChapterSpread = chapterPages.firstOrNull { it > spread } ?: spreads
        ctl.pagesToChapter = ((nextChapterSpread - spread) * per).coerceAtLeast(1)
        ctl.jumpTo = { b, ch -> spread = (list.indexOfPosition(b, ch) / per).coerceIn(0, maxOf(0, spreads - 1)) }
        ctl.jumpToSlider = { v -> spread = v.roundToInt().coerceIn(0, maxOf(0, spreads - 1)) }
        ctl.visibleBlocks = {
            val sl = (0 until per).mapNotNull { list.getOrNull(spread * per + it) }.flatMap { it.slices }
            if (sl.isEmpty()) ctl.block until ctl.block + 1 else sl.minOf { it.block } until sl.maxOf { it.block } + 1
        }
        ctl.visibleText = {
            (0 until per).mapNotNull { list.getOrNull(spread * per + it) }.joinToString("\n") { pg ->
                pg.slices.joinToString("\n") { sl -> book.blocks[sl.block].text.let { t -> t.substring(sl.start.coerceAtMost(t.length), sl.end.coerceAtMost(t.length)) } }
            }
        }

        val w = constraints.maxWidth.toFloat()
        LocalBlockHits.current?.active = spread
        val spreadView: @Composable (Int) -> Unit = { sp ->
            val frame = remember { PageFrame() }
            Box(Modifier.fillMaxSize().background(c.bg).onGloballyPositioned { frame.coords = it }) {
              CompositionLocalProvider(LocalPageTag provides sp, LocalPageFrame provides frame) {
                Row(
                    Modifier.align(Alignment.TopCenter).padding(top = topPad),
                    horizontalArrangement = Arrangement.spacedBy(gutter),
                ) {
                    for (k in 0 until per) {
                        val pi = sp * per + k
                        Box(Modifier.requiredWidth(colW).requiredHeight(colH)) {
                            list.getOrNull(pi)?.let { PageView(it, book, specs) }
                        }
                    }
                }
              }
            }
        }
        // Chapter and page number stay still while pages turn: drawn above the pager, not on the page
        val footer: @Composable BoxScope.() -> Unit = {
            val ch = book.chapters.lastOrNull { it.startBlock <= (list.getOrNull(spread * per)?.firstBlock ?: 0) }?.title.orEmpty()
            Row(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .padding(start = margin, end = margin, bottom = bars.calculateBottomPadding() + 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(ch, color = c.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                Text(if (s.noSpoilers) "${spread * per + 1}" else "${spread * per + 1} / ${list.size}", color = c.muted, fontSize = 11.sp, modifier = Modifier.padding(start = 12.dp))
            }
        }

        if (s.anim.isCurl) {
            ctl.turn = { dir -> curlTurn(dir) }
            CurlPager(
                dark = c.isDark,
                count = spreads, current = spread, onCurrentChange = { spread = it },
                paper = lerpColor(c.bg, if (c.isDark) Color.White else Color.Black, 0.04f),
                registerTurn = { curlTurn = it }, onTap = onTap, onLongPress = onLongPress, page = spreadView,
            )
            footer()
        } else {
            val pager = remember(list, per) { PagerState(currentPage = spread) { spreads } }
            LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { spread = it } }
            LaunchedEffect(spread) { if (pager.currentPage != spread && !pager.isScrollInProgress) pager.scrollToPage(spread) }
            ctl.turn = { dir ->
                scope.launch {
                    val t = (pager.currentPage + dir).coerceIn(0, maxOf(0, spreads - 1))
                    if (anim.value == PageAnim.NONE) pager.scrollToPage(t) else pager.animateScrollToPage(t)
                }
            }
            HorizontalPager(
                state = pager,
                modifier = Modifier.fillMaxSize().pointerInput(dbl != null) { detectTapGestures(onLongPress = { onLongPress(it) }, onDoubleTap = dbl) { if (!tapAt(it)) onTap(Offset(it.x / w, it.y / size.height)) } },
                beyondViewportPageCount = 1,
            ) { sp ->
                Box(Modifier.fillMaxSize().pageTransition(pager, sp, s.anim)) { spreadView(sp) }
            }
            footer()
        }
    }
}

private fun lerpColor(a: Color, b: Color, t: Float) = androidx.compose.ui.graphics.lerp(a, b, t)

/**
 * Draws a page from text layouts measured exactly like the paginator measures them, with the same
 * spacing arithmetic, so what fits in pagination always fits on screen (no clipped bottom line).
 */
@Composable
private fun PageView(page: Page, book: ParsedBook, specs: Map<Block.Kind, BlockSpec>) {
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val hits = LocalBlockHits.current
    val highlights = LocalHighlights.current
    val dark = LocalPageDark.current
    val accent = LocalPageAccent.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val width = constraints.maxWidth
        val bionic = LocalBionic.current
        val dropCap = LocalDropCap.current
        val noteColor = LocalNoteColor.current
        val height = constraints.maxHeight
        val placed = remember(page, specs, width, measurer, highlights, accent, dark, bionic, dropCap, noteColor) {
            var y = 0f
            page.slices.mapIndexed { k, sl ->
                val b = book.blocks[sl.block]
                val spec = specs.getValue(b.kind)
                val w = (width - spec.padStart - spec.padEnd).toInt().coerceAtLeast(1)
                val top = y + spec.topOnPage(k == 0)
                if (b.kind == Block.Kind.IMAGE) {
                    // same box arithmetic as the paginator
                    val box = BookImages.size(book, b.src)?.let { imageBox(it, width, height) } ?: androidx.compose.ui.unit.IntSize(1, 1)
                    y = top + box.height + spec.bottom
                    PlacedSlice(sl.block, null, Offset((width - box.width) / 2f, top), box.width, 0, BookImages.bitmap(book, b.src, box.width), box)
                } else {
                    val styled = styledSlice(b, sl.start, sl.end, accent, highlights[sl.block].orEmpty(), dark, bionic,
                        dropCap && sl.start == 0 && isDropCap(book, sl.block), noteColor)
                    val layout = measurer.measure(styled, spec.forSlice(sl.start, styled), constraints = Constraints.fixedWidth(w), skipCache = true)
                    y = top + layout.size.height + spec.bottom
                    PlacedSlice(sl.block, layout, Offset(spec.padStart, top), w, sl.start)
                }
            }
        }
        val frame = LocalPageFrame.current
        val tag = LocalPageTag.current
        var mine by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
        if (hits != null) {
            val tokens = remember(placed) { placed.map { Any() } }
            DisposableEffect(tokens) { onDispose { tokens.forEach { hits.remove(it) } } }
            LaunchedEffect(mine, frame?.coords, placed) {
                val own = mine?.takeIf { it.isAttached } ?: return@LaunchedEffect
                // measured inside the page area, which sits still under the finger once the page has turned
                val origin = frame?.coords?.takeIf { it.isAttached }?.localPositionOf(own, Offset.Zero) ?: own.positionInRoot()
                placed.forEachIndexed { i, p ->
                    hits.put(tokens[i], p.block, androidx.compose.ui.geometry.Rect(origin + p.at,
                        androidx.compose.ui.geometry.Size(p.width.toFloat(), (p.layout?.size?.height ?: p.box.height).toFloat())), p.layout, p.startChar, tag)
                }
            }
        }
        Canvas(
            Modifier.fillMaxSize()
                .onGloballyPositioned { mine = it }
                .semantics { contentDescription = placed.joinToString("\n") { it.layout?.layoutInput?.text?.text ?: "иллюстрация" } },
        ) {
            for (p in placed) {
                p.layout?.let { drawText(it, topLeft = p.at) }
                val spec = specs[book.blocks[p.block].kind]
                if (spec != null && spec.decorH > 0f && p.layout != null && book.blocks[p.block].kind == Block.Kind.HEADING)
                    drawChapterDecor(spec.decor, measurer, size.width / 2f, p.at.y + p.layout.size.height + 4f * density,
                        spec.decorH, spec.style.fontSize.value / 1.3f, spec.style.color)
                p.image?.let { img ->
                    drawImage(img, dstOffset = androidx.compose.ui.unit.IntOffset(p.at.x.toInt(), p.at.y.toInt()), dstSize = p.box)
                }
            }
        }
    }
}

private class PlacedSlice(
    val block: Int, val layout: androidx.compose.ui.text.TextLayoutResult?, val at: Offset, val width: Int, val startChar: Int,
    val image: androidx.compose.ui.graphics.ImageBitmap? = null, val box: androidx.compose.ui.unit.IntSize = androidx.compose.ui.unit.IntSize.Zero,
)

/** Page-turn effects. Pages with a higher index are drawn on top, so effects animate the incoming page. */
private fun Modifier.pageTransition(pager: PagerState, page: Int, anim: PageAnim): Modifier = this
    .graphicsLayer {
        val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
        when (anim) {
            PageAnim.SLIDE -> {}
            PageAnim.COVER -> {
                // the page being left stays in place; the incoming one slides over it
                if (offset > 0f) translationX = offset * size.width
                else if (offset < 0f) { shadowElevation = 24f }
            }
            PageAnim.FADE -> {
                translationX = offset * size.width
                alpha = (1f - abs(offset)).coerceIn(0f, 1f)
            }
            PageAnim.NONE -> {
                translationX = offset * size.width
                alpha = if (abs(offset) < 0.5f) 1f else 0f
            }
            else -> {} // curls are drawn by CurlPager
        }
    }
    .drawWithContent {
        drawContent()
        if (anim == PageAnim.COVER) {
            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            if (offset > 0f) drawRect(Color.Black, alpha = (offset * 0.35f).coerceIn(0f, 0.35f))
        }
    }

// ---------------- Panels ----------------

@Composable
private fun TopPanel(title: String, chapter: String, c: PageColors, marked: Boolean, onBack: () -> Unit, simple: Boolean = false, onSearch: () -> Unit, onBookmark: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(c.panel).statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(onBack, c, "Назад к библиотеке") { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = c.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(chapter, color = c.muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (simple) return@Row
        RoundIcon(onSearch, c, "Поиск по книге") { Icon(Icons.Rounded.Search, null) }
        Spacer(Modifier.width(6.dp))
        RoundIcon(onBookmark, c, if (marked) "Убрать закладку" else "Добавить закладку") {
            Icon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, tint = if (marked) c.accent else c.text)
        }
    }
}

@Composable
fun RoundIcon(onClick: () -> Unit, c: PageColors, label: String, icon: @Composable () -> Unit) {
    IconButton(
        onClick = onClick,
        colors = IconButtonDefaults.iconButtonColors(containerColor = c.text.copy(alpha = 0.08f), contentColor = c.text),
        modifier = Modifier.semantics { contentDescription = label },
    ) { icon() }
}

@Composable
private fun BottomPanel(
    book: ParsedBook, ctl: ReaderController, c: PageColors, minutesLeft: Int, personal: Boolean,
    onText: () -> Unit, onToc: () -> Unit, onToggleNight: () -> Unit, onAi: () -> Unit,
    simple: Boolean = false, onFont: (Float) -> Unit = {},
    bedtimeOn: Boolean = false, onBedtime: () -> Unit = {}, onAutoScroll: (() -> Unit)? = null,
    canBack: Boolean = false, canForward: Boolean = false, onHistBack: () -> Unit = {}, onHistForward: () -> Unit = {},
    onBeforeSlider: () -> Unit = {}, hideTotal: Boolean = false,
) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragValue else ctl.sliderValue
    val label = if (dragging) "${(value / ctl.sliderMax * 100).roundToInt()}%" else ctl.pageLabel

    Column(Modifier.fillMaxWidth().background(c.panel).navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 8.dp)) {
        if (canBack || canForward) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onHistBack, enabled = canBack) { Text("← Назад", color = if (canBack) c.accent else c.muted, fontSize = 13.sp) }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = onHistForward, enabled = canForward) { Text("Вперёд →", color = if (canForward) c.accent else c.muted, fontSize = 13.sp) }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(if (hideTotal && !dragging) label.substringBefore(" из ") else label, color = c.muted, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
            val pages = ctl.pagesToChapter
            Text(
                buildString {
                    append("до конца главы ")
                    if (pages != null) append("$pages стр. · ")
                    append(formatMinutes(minutesLeft))
                    if (personal) append(" (твой темп)")
                },
                color = c.muted, fontSize = 12.sp, maxLines = 1,
            )
        }
        Box(contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxWidth().height(10.dp).padding(horizontal = 10.dp)) {
                if (ctl.ticks.size in 1..80) for (t in ctl.ticks) {
                    val x = size.width * t
                    drawLine(c.muted.copy(alpha = 0.6f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                }
            }
            Slider(
                value = value.coerceIn(0f, ctl.sliderMax), valueRange = 0f..ctl.sliderMax,
                onValueChange = { dragging = true; dragValue = it },
                onValueChangeFinished = { onBeforeSlider(); ctl.jumpToSlider(dragValue); dragging = false },
                colors = SliderDefaults.colors(thumbColor = c.accent, activeTrackColor = c.accent, inactiveTrackColor = c.text.copy(alpha = 0.15f)),
            )
        }
        if (simple) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            PanelButton("Мельче", c, { onFont(-2f) }) { Text("А−", color = c.text, fontSize = 20.sp) }
            PanelButton("Крупнее", c, { onFont(2f) }) { Text("А+", color = c.text, fontSize = 20.sp) }
            PanelButton(if (c.isDark) "Светлая" else "Ночь", c, onToggleNight) {
                Icon(if (c.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, null)
            }
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceAround) {
            PanelButton("Текст", c, onText) { Icon(Icons.Rounded.TextFields, null) }
            PanelButton("Главы", c, onToc) { Icon(Icons.AutoMirrored.Rounded.FormatListBulleted, null) }
            PanelButton("ИИ", c, onAi) { Icon(Icons.Rounded.AutoAwesome, null) }
            onAutoScroll?.let { PanelButton("Авто", c, it) { Icon(Icons.Rounded.PlayArrow, null) } }
            PanelButton(if (bedtimeOn) "Не спать" else "Сон", c, onBedtime) { Icon(Icons.Rounded.Bedtime, null, tint = if (bedtimeOn) c.accent else c.text) }
            PanelButton(if (c.isDark) "Светлая" else "Ночь", c, onToggleNight) {
                Icon(if (c.isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, null)
            }
        }
    }
}

@Composable
fun PanelButton(label: String, c: PageColors, onClick: () -> Unit, icon: @Composable () -> Unit) {
    TextButton(onClick = onClick, shape = RoundedCornerShape(16.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
                CompositionLocalProvider(LocalContentColor provides c.text) { icon() }
            }
            Spacer(Modifier.height(2.dp))
            Text(label, color = c.text, fontSize = 12.sp)
        }
    }
}


/** Session cache of paragraph translations for the bilingual mode. */
private val translationCache = java.util.concurrent.ConcurrentHashMap<String, String>()

@Composable
private fun TranslationLine(text: String, spec: BlockSpec, c: PageColors) {
    val ctx = LocalContext.current
    val d = LocalDensity.current
    val tr by produceState(translationCache[text], text) {
        if (value != null) return@produceState
        value = runCatching {
            val src = io.github.galis228.materialereader.data.Translate.detect(text)
            io.github.galis228.materialereader.data.Translate.translate(ctx, text, src).text
        }.getOrNull()?.takeIf { it.isNotBlank() && it.trim() != text.trim() }?.also { if (translationCache.size > 3000) translationCache.clear(); translationCache[text] = it }
    }
    val t = tr ?: return
    with(d) {
        Text(
            t, style = spec.style.copy(color = c.muted, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic,
                fontSize = spec.style.fontSize * 0.9f, textIndent = null),
            modifier = Modifier.fillMaxWidth().padding(start = spec.padStart.toDp() + 12.dp, bottom = spec.bottom.toDp() + 4.dp)
                .drawBehind { drawLine(c.accent.copy(alpha = 0.4f), Offset(-8.dp.toPx(), 0f), Offset(-8.dp.toPx(), size.height), 2.dp.toPx()) },
        )
    }
}

/**
 * Two-finger gestures over the page: pinch changes the font size (applied when the fingers lift),
 * a vertical two-finger swipe runs a chosen action. Two fingers never scroll or turn the page.
 */
private fun Modifier.twoFingers(swipes: Boolean, onPinch: (Float) -> Unit, onPinchEnd: (Float) -> Unit, onSwipe: (up: Boolean) -> Unit) =
    pointerInput(swipes) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            var startDist = 0f; var startY = 0f; var mode = 0; var ratio = 1f; var dy = 0f
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                val down = ev.changes.filter { it.pressed }
                if (down.isEmpty()) break
                if (down.size >= 2) {
                    val a = down[0].position; val b = down[1].position
                    val d = (a - b).getDistance(); val cy = (a.y + b.y) / 2
                    if (startDist == 0f) { startDist = d.coerceAtLeast(1f); startY = cy }
                    ratio = d / startDist; dy = cy - startY
                    if (mode == 0) mode = when {
                        abs(ratio - 1f) > 0.12f -> 1
                        swipes && abs(dy) > 60.dp.toPx() -> 2
                        else -> 0
                    }
                    if (mode == 1) onPinch(ratio)
                    ev.changes.forEach { it.consume() }
                }
            }
            if (mode == 1) onPinchEnd(ratio)
            if (mode == 2) onSwipe(dy < 0)
        }
    }


/** At the last page: read the next volume straight on, or say which book continues this one (it becomes the next volume). */
@Composable
private fun EndOfBookCard(id: String, onOpenBook: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { Library.get(ctx) }
    val books by library.books.collectAsState()
    val me = books.firstOrNull { it.id == id } ?: return
    val next = remember(books) { library.nextInSeries(id) }
    var picking by remember { mutableStateOf(false) }
    androidx.compose.material3.Surface(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), shape = RoundedCornerShape(28.dp),
        color = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 10.dp) {
        Column(Modifier.padding(18.dp, 14.dp, 10.dp, 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (next != null) "Дальше по серии" else "Книга закончилась. Есть продолжение?", Modifier.weight(1f),
                    style = androidx.compose.material3.MaterialTheme.typography.titleMedium)
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Clear, "Закрыть") }
            }
            if (next != null) Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                BookCover(next, Modifier.width(40.dp).height(60.dp), corner = 4.dp, titleSize = 6)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(next.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                    Text("серия «${me.series}»", style = androidx.compose.material3.MaterialTheme.typography.labelSmall)
                }
                androidx.compose.material3.Button(onClick = { onClose(); onOpenBook(next.id) }) { Text("Читать") }
            } else Row(Modifier.padding(top = 6.dp, end = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Button(onClick = { picking = true }) { Text("Выбрать продолжение") }
                androidx.compose.material3.TextButton(onClick = onClose) { Text("Нет") }
            }
        }
    }
    if (picking) {
        var q by remember { mutableStateOf("") }
        androidx.compose.material3.AlertDialog(onDismissRequest = { picking = false }, title = { Text("Какая книга дальше?") }, text = {
            Column {
                androidx.compose.material3.OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Название или автор") })
                androidx.compose.foundation.lazy.LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                    // the same author first: the sequel is most likely theirs
                    val list = books.filter { it.id != id && !it.isComic && !it.hidden && (q.isBlank() || foldContains(it.title, q) || foldContains(it.author, q)) }
                        .sortedWith(compareByDescending<io.github.galis228.materialereader.data.BookEntry> { it.author.isNotBlank() && it.author == me.author }.thenBy { it.title })
                    items(list.size) { i ->
                        val b = list[i]
                        Row(Modifier.fillMaxWidth().clickable {
                            picking = false
                            scope.launch {
                                if (me.series.isNotBlank()) library.setSeries(me.series, library.seriesBooks(me.series).map { it.id }.filter { it != b.id } + b.id)
                                else library.setSeries(io.github.galis228.materialereader.data.SeriesGuess.nameFor(listOf(me, b)), listOf(me.id, b.id))
                            }
                        }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BookCover(b, Modifier.width(30.dp).height(45.dp), corner = 3.dp, titleSize = 5)
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (b.author.isNotBlank()) Text(b.author, style = androidx.compose.material3.MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }, confirmButton = { androidx.compose.material3.TextButton(onClick = { picking = false }) { Text("Отмена") } })
    }
}

/** Blocks paragraph focus can rest on. */
private val FOCUS_KINDS = setOf(Block.Kind.PARAGRAPH, Block.Kind.QUOTE, Block.Kind.VERSE, Block.Kind.EPIGRAPH, Block.Kind.HEADING)

/** The phone's own brightness as 0…1 (a rough guess: the system curve isn't linear). */
private fun systemBrightness(ctx: android.content.Context): Float =
    runCatching { android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS) / 255f }
        .getOrDefault(0.5f).coerceIn(0.01f, 1f)

/**
 * A finger sliding up or down along the left or right edge. The touch is watched before the page sees it and taken
 * only once it clearly goes up or down, so taps on the edge still turn pages and sideways swipes still reach the pager.
 * [onDrag] gets the move as a share of the screen's height, up = positive.
 */
private fun Modifier.edgeSwipe(
    enabled: Boolean, onStart: (left: Boolean) -> Unit, onDrag: (left: Boolean, delta: Float) -> Unit, onEnd: (left: Boolean) -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val start = rememberUpdatedState(onStart); val drag = rememberUpdatedState(onDrag); val end = rememberUpdatedState(onEnd)
    pointerInput(Unit) {
        val edge = 28.dp.toPx()
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
            val left = down.position.x < edge
            if (!left && down.position.x <= size.width - edge) return@awaitEachGesture
            var active = false
            var acc = Offset.Zero
            while (true) {
                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                if (ev.changes.size > 1) break
                val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                if (!ch.pressed) { if (active) ch.consume(); break }
                val d = ch.position - ch.previousPosition
                if (!active) {
                    acc += d
                    val slop = viewConfiguration.touchSlop
                    if (abs(acc.y) > slop && abs(acc.y) > abs(acc.x) * 1.5f) { active = true; start.value(left) }
                    else if (abs(acc.x) > slop) break
                }
                if (active) { ch.consume(); drag.value(left, -d.y / size.height.coerceAtLeast(1)) }
            }
            if (active) end.value(left)
        }
    }
}

/** «Где я остановился»: a soft band over the line reading stopped at, with a mark in the margin and a short label. */
@Composable
private fun ResumeMark(r: androidx.compose.ui.geometry.Rect, c: PageColors) {
    val d = LocalDensity.current
    Box(Modifier.fillMaxSize()) {
        with(d) {
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset(0, r.top.roundToInt()) }.fillMaxWidth().height(r.height.toDp())
                .background(c.accent.copy(alpha = 0.13f)))
            Box(Modifier.offset { androidx.compose.ui.unit.IntOffset((r.left - 12.dp.toPx()).roundToInt().coerceAtLeast(2), r.top.roundToInt()) }
                .size(4.dp, r.height.toDp()).background(c.accent, RoundedCornerShape(2.dp)))
            val above = r.top > 48.dp.toPx()
            androidx.compose.material3.Surface(
                shape = RoundedCornerShape(12.dp), color = c.accent, contentColor = c.bg, shadowElevation = 2.dp,
                modifier = Modifier.offset {
                    androidx.compose.ui.unit.IntOffset(r.left.roundToInt(), if (above) (r.top - 30.dp.toPx()).roundToInt() else (r.bottom + 6.dp.toPx()).roundToInt())
                },
            ) { Text(if (above) "Продолжение отсюда ↓" else "Продолжение отсюда ↑", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), fontSize = 12.sp) }
        }
    }
}

/** TalkBack and other screen readers turn touches into exploration: then gestures on the edges stay out of the way. */
private fun touchExploration(ctx: android.content.Context): Boolean =
    ctx.getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
