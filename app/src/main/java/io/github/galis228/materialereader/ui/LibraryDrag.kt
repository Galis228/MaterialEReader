package io.github.galis228.materialereader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.BookEntry
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/**
 * A book dragged over the library: a long press lifts it, it follows the finger, and let go over another book
 * (or a series stack) it joins it. A long press without moving still opens the book's menu.
 */
class BookDrag {
    var id by mutableStateOf<String?>(null); private set
    var book by mutableStateOf<BookEntry?>(null); private set
    var pos by mutableStateOf(Offset.Zero); private set
    var over by mutableStateOf<String?>(null); private set
    private val bounds = HashMap<String, Rect>()

    fun place(key: String, r: Rect) { bounds[key] = r }
    fun forget(key: String) { bounds.remove(key) }
    fun boundsOf(key: String) = bounds[key]
    fun start(key: String, b: BookEntry, p: Offset) { id = key; book = b; pos = p; over = null }
    fun move(p: Offset) { pos = p; over = bounds.entries.firstOrNull { it.key != id && it.value.contains(p) }?.key }
    fun stop() { id = null; book = null; over = null }
}

/** Keeps [key]'s place on the screen known to [drag] while it's shown. */
@Composable
fun Modifier.dropPlace(key: String, drag: BookDrag): Modifier {
    DisposableEffect(key) { onDispose { drag.forget(key) } }
    val lifted = drag.over == key
    return this.onGloballyPositioned { drag.place(key, it.boundsInRoot()) }
        .graphicsLayer { if (lifted) { scaleX = 1.07f; scaleY = 1.07f } }
        .then(if (lifted) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)) else Modifier)
}

/**
 * Tap, long press and drag for a book or a stack. [book] null = it can't be dragged (a stack), only dropped on.
 * [onDrop] gets the dragged key and the key it was let go over.
 */
@Composable
fun Modifier.bookGestures(key: String, book: BookEntry?, drag: BookDrag, draggable: Boolean,
                          onTap: () -> Unit, onLong: () -> Unit, onDrop: (String, String) -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val tap by rememberUpdatedState(onTap)
    val long by rememberUpdatedState(onLong)
    val drop by rememberUpdatedState(onDrop)
    val moveMin = with(LocalDensity.current) { 20.dp.toPx() }
    return this.pointerInput(key, draggable, book) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var released = false
            val quick = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull false
                    if (!c.pressed) { released = true; c.consume(); return@withTimeoutOrNull true }
                    if ((c.position - down.position).getDistance() > viewConfiguration.touchSlop) return@withTimeoutOrNull false
                }
                @Suppress("UNREACHABLE_CODE") false
            }
            when {
                quick == true && released -> tap()
                quick == false -> return@awaitEachGesture // a scroll, not ours
                else -> {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    val origin = drag.boundsOf(key)?.topLeft ?: Offset.Zero
                    val canDrag = draggable && book != null
                    if (canDrag) drag.start(key, book!!, origin + down.position)
                    var moved = false
                    while (true) {
                        val c = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!c.pressed) { c.consume(); break }
                        c.consume()
                        val p = origin + c.position
                        if ((c.position - down.position).getDistance() > moveMin) moved = true
                        if (canDrag) drag.move(p)
                    }
                    val target = drag.over
                    if (canDrag) drag.stop()
                    if (!moved || !canDrag) long() else if (target != null && target != key) drop(key, target)
                }
            }
        }
    }
}

/** The lifted book under the finger, with a hint of what letting go will do. */
@Composable
fun BookDragLayer(drag: BookDrag, hint: (String?) -> String) {
    val b = drag.book ?: return
    var me by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().onGloballyPositioned { me = it.positionInRoot() }) {
        val p = drag.pos - me
        Column(Modifier.offset { IntOffset((p.x - 55.dp.toPx()).roundToInt(), (p.y - 90.dp.toPx()).roundToInt()) }.width(110.dp),
            horizontalAlignment = Alignment.CenterHorizontally) {
            BookCover(b, Modifier.fillMaxWidth().aspectRatio(.68f).rotate(-4f).graphicsLayer { shadowElevation = 24f; alpha = .92f })
            Surface(Modifier.padding(top = 6.dp), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                Text(hint(drag.over), Modifier.padding(horizontal = 10.dp, vertical = 5.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                    maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A series shown as one card: the covers stacked, the name and how far along. */
@Composable
fun SeriesStack(name: String, books: List<BookEntry>, modifier: Modifier) {
    val reading = books.indexOfFirst { it.started && !it.finished }
    val done = books.count { it.finished }
    Column(modifier) {
        Box(Modifier.fillMaxWidth().aspectRatio(.68f)) {
            books.take(3).reversed().forEachIndexed { k, b ->
                val depth = minOf(books.size, 3) - 1 - k
                BookCover(b, Modifier.fillMaxSize().padding(start = (depth * 6).dp, top = (depth * 4).dp, end = ((2 - depth).coerceAtLeast(0) * 0).dp)
                    .graphicsLayer { translationX = depth * 7.dp.toPx(); translationY = -depth * 5.dp.toPx(); rotationZ = depth * 3f; alpha = 1f - depth * .12f })
            }
            Surface(Modifier.align(Alignment.BottomStart).padding(6.dp), shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primary) {
                Text("${books.size} " + if (books.size in 2..4) "книги" else "книг", Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(when {
            reading >= 0 -> "серия · читаю ${reading + 1}-ю"
            done == books.size -> "серия · прочитана"
            done > 0 -> "серия · прочитано $done из ${books.size}"
            else -> "серия"
        }, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

/** «Похоже на серию»: the library noticed books that belong together. */
@Composable
fun SeriesSuggestionCard(name: String, books: List<BookEntry>, more: Int, onJoin: () -> Unit, onNo: () -> Unit) {
    Surface(Modifier.fillMaxWidth().padding(16.dp, 6.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(58.dp).height(64.dp)) {
                books.take(3).forEachIndexed { k, b -> BookCover(b, Modifier.offset(x = (k * 12).dp).width(34.dp).height(50.dp).padding(top = (k * 4).dp), corner = 4.dp, titleSize = 5) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                Text("Похоже на серию «$name»", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("${books.size} " + (if (books.size in 2..4) "книги" else "книг") + (if (more > 0) " · ещё $more похожих" else ""), style = MaterialTheme.typography.labelMedium)
            }
            Column(horizontalAlignment = Alignment.End) {
                androidx.compose.material3.FilledTonalButton(onClick = onJoin, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Объединить") }
                androidx.compose.material3.TextButton(onClick = onNo, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("Не серия") }
            }
        }
    }
}
