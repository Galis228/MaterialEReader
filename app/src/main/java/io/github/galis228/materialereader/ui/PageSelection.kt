package io.github.galis228.materialereader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.visibleAnswer
import io.github.galis228.materialereader.data.Translate
import io.github.galis228.materialereader.data.Highlight
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** A selection made on the page: paragraph and characters [start, end). */
data class PageSel(val block: Int, val start: Int, val end: Int)

/**
 * Selection right on the page: the text is marked where it stands, two handles stretch it, and a small bar above it
 * gives colours, translation and meaning; «…» opens everything else.
 */
@Composable
fun PageSelectionLayer(
    sel: PageSel, hits: BlockHits, blockText: String, c: PageColors, tick: Any?,
    bookId: String, bookTitle: String, existing: List<Highlight>,
    onChange: (PageSel) -> Unit, onHighlight: (Int) -> Unit, onRemoveHighlight: () -> Unit, onMore: () -> Unit, onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var boxSize by remember { mutableStateOf(androidx.compose.ui.unit.IntSize.Zero) }
    // pieces of the paragraph on screen and the selection's outline in each (re-read when the page moves: [tick])
    @Suppress("UNUSED_EXPRESSION") tick
    val pieces = hits.piecesOf(sel.block)
    val shapes = pieces.mapNotNull { h ->
        val l = h.layout ?: return@mapNotNull null
        val n = l.layoutInput.text.length
        val a = (sel.start - h.startChar).coerceIn(0, n); val b = (sel.end - h.startChar).coerceIn(0, n)
        if (a >= b) null else Triple(h, l.getPathForRange(a, b), Rect(h.rect.left + l.getBoundingBox(a).left, h.rect.top + l.getBoundingBox(a).top, h.rect.left + l.getBoundingBox(b - 1).right, h.rect.top + l.getBoundingBox(b - 1).bottom))
    }
    fun caret(at: Int, end: Boolean): Offset? = pieces.firstNotNullOfOrNull { h ->
        val l = h.layout ?: return@firstNotNullOfOrNull null
        val n = l.layoutInput.text.length; val k = at - h.startChar
        if (k < 0 || k > n || (end && k == 0) || (!end && k == n)) null
        else { val r = l.getCursorRect(k); Offset(h.rect.left + r.left, h.rect.top + r.bottom) }
    }
    val startPt = caret(sel.start, false); val endPt = caret(sel.end, true)
    val selected = blockText.substring(sel.start.coerceIn(0, blockText.length), sel.end.coerceIn(0, blockText.length)).trim()
    var result by remember(sel) { mutableStateOf<String?>(null) }
    var resultTitle by remember(sel) { mutableStateOf("") }
    var busy by remember(sel) { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    fun translate() {
        job?.cancel(); busy = true; resultTitle = "Перевод"; result = null
        job = scope.launch {
            runCatching {
                val src = Translate.detect(selected)
                if (Translate.needsDownload(ctx, src)) result = "Скачиваю языковой пакет (около 30 МБ, один раз)…"
                result = Translate.translate(ctx, selected, src).text
                resultTitle = "Перевод · ${Translate.name(src)}"
            }.onFailure { result = "Перевод не получился: ${it.message}" }
            busy = false
        }
    }
    fun meaning() {
        job?.cancel(); busy = true; resultTitle = "Значение"; result = null
        io.github.galis228.materialereader.data.Stats.get(ctx).bump("meaning")
        job = scope.launch {
            runCatching {
                val ai = Ai.get(ctx)
                val sys = "Ты — толковый словарь для читателя. Отвечай коротко, на языке вопроса."
                val user = "Объясни значение «$selected» в этом предложении: «${sentenceAround(blockText, sel.start until sel.end)}». Одно-два предложения, затем 2–3 синонима."
                val local = runCatching { ai.onDevice() }.getOrNull()
                (if (local != null) ai.streamWith(local, io.github.galis228.materialereader.ai.AiTask.WORDS, sys, user, 0.2f, 300) else ai.stream(sys, user, 0.2f, 300))
                    .collect { result = visibleAnswer(it) }
            }.onFailure { result = it.message ?: "ИИ не ответил" }
            busy = false
        }
    }

    Box(Modifier.fillMaxSize().onGloballyPositioned { origin = it.positionInRoot() }.onSizeChanged { boxSize = it }) {
        // the marked text
        Canvas(Modifier.fillMaxSize()) {
            shapes.forEach { (h, path, _) ->
                val p = Path().apply { addPath(path, h.rect.topLeft - origin) }
                drawPath(p, c.accent.copy(alpha = .32f))
            }
        }
        // the two handles: drag to take more words or fewer
        val handle = 22.dp
        @Composable
        fun Handle(pt: Offset, isStart: Boolean) {
            var drag by remember { mutableStateOf(Offset.Zero) }
            var base by remember { mutableStateOf(pt) }
            val ptNow by rememberUpdatedState(pt)
            val selNow by rememberUpdatedState(sel)
            val change by rememberUpdatedState(onChange)
            val hp = with(density) { handle.toPx() }
            Box(Modifier.offset { IntOffset((pt.x - origin.x - (if (isStart) hp else 0f)).roundToInt(), (pt.y - origin.y).roundToInt()) }
                .size(handle).pointerInput(isStart) {
                    detectDragGestures(onDragStart = { drag = Offset.Zero; base = ptNow }) { ch, d ->
                        ch.consume(); drag += d
                        val cur = selNow
                        // the finger is under the line: look a little above it for the character
                        val p = base + drag + Offset(if (isStart) -hp / 2 else hp / 2, -hp * 0.9f)
                        val h = hits.hitAt(p)?.takeIf { it.block == cur.block } ?: return@detectDragGestures
                        val k = h.charAt(p) ?: return@detectDragGestures
                        if (isStart) { val a = wordAt(blockText, k).first; if (a < cur.end && a != cur.start) change(cur.copy(start = a)) }
                        else { val b = (wordAt(blockText, k).last + 1).coerceAtMost(blockText.length); if (b > cur.start && b != cur.end) change(cur.copy(end = b)) }
                    }
                }) {
                Canvas(Modifier.fillMaxSize()) {
                    // a drop with its point at the text: like the system's selection handles
                    val r = size.width / 2
                    val cx = if (isStart) size.width - r else r
                    drawCircle(c.accent, r, Offset(cx, r + r * .2f))
                    drawRect(c.accent, if (isStart) Offset(cx, 0f) else Offset(0f, 0f), androidx.compose.ui.geometry.Size(r, r))
                }
            }
        }
        startPt?.let { Handle(it, true) }
        endPt?.let { Handle(it, false) }

        // the bar above the selection (or below, when the selection is near the top)
        val top = shapes.minOfOrNull { it.third.top } ?: return@Box
        val bottom = shapes.maxOf { it.third.bottom }
        val barH = with(density) { 52.dp.toPx() }
        val above = top - origin.y > barH + with(density) { 40.dp.toPx() }
        val y = if (above) top - origin.y - barH - with(density) { 10.dp.toPx() } else bottom - origin.y + with(density) { 30.dp.toPx() }
        Column(Modifier.offset { IntOffset(0, y.roundToInt()) }.fillMaxWidth().padding(horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (!above) ResultCard(result, resultTitle, busy, c) { result = null; job?.cancel(); busy = false }
            Surface(shape = RoundedCornerShape(26.dp), color = c.panel, contentColor = c.text, shadowElevation = 6.dp) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    HighlightColors.forEachIndexed { i, col ->
                        val on = existing.any { it.color == i && (it.whole || (it.start < sel.end && sel.start < it.end)) }
                        Box(Modifier.padding(horizontal = 3.dp).size(28.dp).clip(CircleShape).background(col)
                            .border(if (on) 2.5f.dp else 0.dp, c.text, CircleShape).clickable { if (on) onRemoveHighlight() else onHighlight(i) })
                    }
                    Spacer(Modifier.width(4.dp))
                    IconButton(onClick = { translate() }) { Icon(Icons.Rounded.Translate, "Перевести") }
                    IconButton(onClick = { meaning() }) { Icon(Icons.AutoMirrored.Rounded.MenuBook, "Значение") }
                    IconButton(onClick = onMore) { Icon(Icons.Rounded.MoreHoriz, "Ещё: заметка, карточки, копировать, ИИ") }
                }
            }
        }
        if (above && (result != null || busy)) {
            // shown at the top of the screen, out of the way of the text being read
            Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(12.dp)) { ResultCard(result, resultTitle, busy, c) { result = null; job?.cancel(); busy = false } }
        }
    }
}

@Composable
private fun ResultCard(text: String?, title: String, busy: Boolean, c: PageColors, onClose: () -> Unit) {
    if (text == null && !busy) return
    Surface(shape = RoundedCornerShape(18.dp), color = c.panel, contentColor = c.text, shadowElevation = 6.dp, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = c.accent, fontSize = 13.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) { Icon(Icons.Rounded.Clear, "Закрыть", Modifier.size(16.dp)) }
            }
            if (busy && text.isNullOrEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth().padding(end = 10.dp))
            text?.let { Text(it, fontSize = 15.sp, lineHeight = 21.sp, modifier = Modifier.padding(end = 10.dp).heightIn(max = 180.dp).verticalScroll(rememberScrollState())) }
        }
    }
}
