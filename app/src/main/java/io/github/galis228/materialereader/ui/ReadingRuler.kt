package io.github.galis228.materialereader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/** Looks of the reading ruler. */
enum class RulerStyle(val title: String) {
    BAR("Полоса"), UNDERLINE("Подчёркивание"), FRAME("Рамка"), DIM("Затемнение вокруг"),
    STRIPES("Полоски"), RULER("Линейка"), AUTUMN("Осень"),
}

/** The reading ruler: which look, how many lines, colour, how much the rest dims, rounding, frame width and where it stands. */
data class RulerCfg(
    val on: Boolean = false, val style: RulerStyle = RulerStyle.BAR, val lines: Int = 1, val color: Long = 0xFFB7E37A,
    val dim: Float = 0.35f, val radius: Int = 8, val border: Int = 2, val pos: Float = 0.42f,
    /** Volume keys move the ruler a line at a time (and turn the page at its end). */
    val vol: Boolean = true,
    /** On a new page the ruler goes back to the first line. */
    val top: Boolean = true,
) {
    fun json(): String = JSONObject().put("on", on).put("st", style.name).put("ln", lines).put("c", color).put("dim", dim.toDouble())
        .put("r", radius).put("b", border).put("pos", pos.toDouble()).put("v", vol).put("t", top).toString()
    companion object {
        fun of(s: String): RulerCfg = runCatching {
            val o = JSONObject(s)
            RulerCfg(o.optBoolean("on"), runCatching { RulerStyle.valueOf(o.getString("st")) }.getOrDefault(RulerStyle.BAR), o.optInt("ln", 1).coerceIn(1, 5),
                o.optLong("c", 0xFFB7E37A), o.optDouble("dim", .35).toFloat(), o.optInt("r", 8), o.optInt("b", 2), o.optDouble("pos", .42).toFloat(),
                o.optBoolean("v", true), o.optBoolean("t", true))
        }.getOrDefault(RulerCfg())
        val COLORS = listOf(0xFFB7E37A, 0xFFFFE07A, 0xFF8FD3FF, 0xFFFFA8C5, 0xFFC8A8FF, 0xFFFFB46B, 0xFFFFFFFF, 0xFF5ED3B6)
    }
}

/**
 * The ruler over the page: a window over [lines] lines, the rest dimmed. It moves by dragging the band itself
 * (or the grip on the right edge); a tap or a long press on the band goes on to the page, a sideways swipe turns it.
 * [pos] is the band's centre as a fraction of the height; [onPos] follows the finger, [onCommit] gets the final place.
 */
@Composable
fun ReadingRulerOverlay(
    cfg: RulerCfg, lineHeightPx: Float, dark: Boolean, pos: Float,
    onPos: (Float) -> Unit, onCommit: (Float) -> Unit,
    onTap: (Offset) -> Unit = {}, onLongPress: (Offset) -> Unit = {}, onSwipe: (Int) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    var h by remember { mutableIntStateOf(0) }
    val cur by rememberUpdatedState(pos)
    // the gesture handlers live long; they always call the latest callbacks
    val onPos by rememberUpdatedState(onPos)
    val onCommit by rememberUpdatedState(onCommit)
    val onTap by rememberUpdatedState(onTap)
    val onLongPress by rememberUpdatedState(onLongPress)
    val onSwipe by rememberUpdatedState(onSwipe)
    val tm = rememberTextMeasurer()
    val density = LocalDensity.current
    val swipeMin = with(density) { 56.dp.toPx() }
    val pad = with(density) { 10.dp.toPx() }
    Box(modifier.fillMaxSize().onSizeChanged { h = it.height }) {
        Canvas(Modifier.fillMaxSize()) { drawRuler(cfg, pos, lineHeightPx, dark, tm) }
        if (h > 0) {
            val bandH = lineHeightPx * cfg.lines
            val top = (pos * h - bandH / 2).coerceIn(0f, (h - bandH).coerceAtLeast(0f)) - pad
            // the band itself: drag it up and down; taps and long presses pass to the page under it
            Box(Modifier.fillMaxWidth().padding(end = 24.dp).height(with(density) { (bandH + 2 * pad).toDp() })
                .offset { IntOffset(0, top.roundToInt()) }
                .pointerInput(h) {
                    detectTapGestures(
                        onTap = { onTap(it + Offset(0f, (cur * h - bandH / 2).coerceIn(0f, (h - bandH).coerceAtLeast(0f)) - pad)) },
                        onLongPress = { onLongPress(it + Offset(0f, (cur * h - bandH / 2).coerceIn(0f, (h - bandH).coerceAtLeast(0f)) - pad)) },
                    )
                }
                .pointerInput(h) {
                    var acc = Offset.Zero; var mode = 0 // 1 = moving the ruler, 2 = a sideways swipe
                    detectDragGestures(
                        onDragStart = { acc = Offset.Zero; mode = 0 },
                        onDragEnd = {
                            if (mode == 1) onCommit(cur)
                            if (mode == 2 && kotlin.math.abs(acc.x) > swipeMin) onSwipe(if (acc.x < 0) 1 else -1)
                        },
                        onDragCancel = { if (mode == 1) onCommit(cur) },
                    ) { ch, d ->
                        ch.consume(); acc += d
                        if (mode == 0) mode = if (kotlin.math.abs(acc.y) >= kotlin.math.abs(acc.x)) 1 else 2
                        if (mode == 1) onPos((cur + d.y / h).coerceIn(.03f, .97f))
                    }
                })
            // the grip on the right edge
            Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, (top + pad + bandH / 2 - with(density) { 22.dp.toPx() }).roundToInt()) }
                .size(22.dp, 44.dp).clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp))
                .background(Color(cfg.color).copy(alpha = .85f))
                .pointerInput(h) {
                    detectDragGestures(onDragEnd = { onCommit(cur) }, onDragCancel = { onCommit(cur) }) { ch, d -> ch.consume(); onPos((cur + d.y / h).coerceIn(.03f, .97f)) }
                }) {
                Column(Modifier.align(Alignment.Center), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(3) { Box(Modifier.size(10.dp, 2.dp).background(Color.Black.copy(alpha = .35f), CircleShape)) }
                }
            }
        }
    }
}

/** Centres of the text lines on the screen, top to bottom (in the page's coordinates). */
fun lineCenters(hits: BlockHits, height: Float): List<Float> {
    val out = ArrayList<Float>()
    for (hit in hits.visible()) {
        val l = hit.layout ?: continue
        for (i in 0 until l.lineCount) {
            val y = hit.rect.top + (l.getLineTop(i) + l.getLineBottom(i)) / 2f
            if (y > 0f && y < height) out.add(y)
        }
    }
    out.sort()
    // one centre per line even when two pieces overlap
    val res = ArrayList<Float>()
    for (y in out) if (res.isEmpty() || y - res.last() > 4f) res.add(y)
    return res
}

/** Where the band's centre goes to cover [lines] lines starting at the line whose centre is [first]. */
fun rulerCenter(first: Float, lines: Int, lineH: Float) = first + (lines - 1) * lineH / 2f

private fun DrawScope.drawRuler(cfg: RulerCfg, pos: Float, lineH: Float, dark: Boolean, tm: androidx.compose.ui.text.TextMeasurer) {
    val c = Color(cfg.color)
    val bandH = lineH * cfg.lines
    val top = (pos * size.height - bandH / 2).coerceIn(0f, (size.height - bandH).coerceAtLeast(0f))
    val win = Rect(0f, top, size.width, top + bandH)
    val r = CornerRadius(cfg.radius.dp.toPx())
    val shade = Color.Black.copy(alpha = if (cfg.style == RulerStyle.DIM) maxOf(cfg.dim, .45f) else cfg.dim)
    // the rest of the page, dimmed
    if (shade.alpha > 0.01f) {
        drawRect(shade, Offset.Zero, Size(size.width, win.top))
        drawRect(shade, Offset(0f, win.bottom), Size(size.width, size.height - win.bottom))
    }
    val margin = 14.dp.toPx()
    when (cfg.style) {
        RulerStyle.BAR -> drawRoundRect(c.copy(alpha = if (dark) .22f else .35f), win.topLeft, win.size, r)
        RulerStyle.UNDERLINE -> drawLine(c, Offset(win.left + 12.dp.toPx(), win.bottom - 2.dp.toPx()), Offset(win.right - 12.dp.toPx(), win.bottom - 2.dp.toPx()), cfg.border.coerceAtLeast(1).dp.toPx() + 1f)
        RulerStyle.FRAME -> drawRoundRect(c, Offset(4.dp.toPx(), win.top), Size(size.width - 8.dp.toPx(), bandH), r, style = Stroke(cfg.border.coerceAtLeast(1).dp.toPx()))
        RulerStyle.DIM -> {}
        RulerStyle.STRIPES -> {
            // a bright strip above and below the window, with diagonal stripes
            listOf(Rect(0f, win.top - margin, size.width, win.top), Rect(0f, win.bottom, size.width, win.bottom + margin)).forEach { s ->
                drawRect(c, s.topLeft, s.size)
                clipRect(s.left, s.top, s.right, s.bottom) {
                    var x = -s.height
                    while (x < size.width) { drawLine(Color.White.copy(alpha = .55f), Offset(x, s.bottom), Offset(x + s.height, s.top), 3.dp.toPx()); x += 14.dp.toPx() }
                }
            }
            drawRoundRect(c, win.topLeft, win.size, r, style = Stroke(1.5f.dp.toPx()))
        }
        RulerStyle.RULER -> {
            // a wooden ruler above the line, with centimetre marks
            val wood = Color(0xFFE6CFA3); val ink = Color(0xFF6B4E2E)
            val rt = win.top - 22.dp.toPx()
            drawRoundRect(wood, Offset(0f, rt), Size(size.width, 22.dp.toPx()), CornerRadius(4.dp.toPx()))
            val step = size.width / 36f
            for (i in 0..36) {
                val x = i * step; val long = i % 2 == 0
                drawLine(ink, Offset(x, rt), Offset(x, rt + (if (long) 9 else 5).dp.toPx()), 1f)
                if (long && i in 2..34) drawText(tm, "${i / 2}", Offset(x - 3.dp.toPx(), rt + 9.dp.toPx()), TextStyle(fontSize = 8.sp, color = ink))
            }
            drawRoundRect(wood, Offset(0f, win.bottom), Size(size.width, 8.dp.toPx()), CornerRadius(3.dp.toPx()))
            drawRoundRect(ink.copy(alpha = .5f), Offset(2.dp.toPx(), win.top), Size(size.width - 4.dp.toPx(), bandH), r, style = Stroke(1.dp.toPx()))
        }
        RulerStyle.AUTUMN -> {
            val band = Color(0xFFF3E3C3)
            drawRect(band, Offset(0f, win.top - margin), Size(size.width, margin)); drawRect(band, Offset(0f, win.bottom), Size(size.width, margin))
            val leaves = listOf(Color(0xFFD9822B), Color(0xFFB3401F), Color(0xFFE8B23A), Color(0xFF8A5A2B))
            for (i in 0 until 18) {
                val x = (i * 97 % 100) / 100f * size.width
                val y = if (i % 2 == 0) win.top - margin / 2 else win.bottom + margin / 2
                leaf(Offset(x, y), 5.dp.toPx() + (i % 3) * 1.5f.dp.toPx(), leaves[i % leaves.size], i * 37f)
            }
            drawRoundRect(Color.White.copy(alpha = if (dark) .10f else .0f), win.topLeft, win.size, r)
            drawRoundRect(Color(0xFFB3401F), win.topLeft, win.size, r, style = Stroke(1.5f.dp.toPx()))
        }
    }
}

private fun DrawScope.leaf(at: Offset, s: Float, c: Color, angle: Float) {
    val p = Path().apply { moveTo(0f, -s); quadraticTo(s * .9f, 0f, 0f, s); quadraticTo(-s * .9f, 0f, 0f, -s); close() }
    val m = androidx.compose.ui.graphics.Matrix().apply { translate(at.x, at.y); rotateZ(angle) }
    p.transform(m)
    drawPath(p, c)
}

/** Ruler settings with a live preview: looks, lines, colour, dimming, rounding, frame and saved looks of your own. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulerEditor(cfg: RulerCfg, dark: Boolean, onChange: (RulerCfg) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ruler_saved", 0) }
    var saved by remember { mutableStateOf(runCatching { JSONArray(prefs.getString("list", "[]")).let { a -> (0 until a.length()).map { RulerCfg.of(a.getString(it)) } } }.getOrDefault(emptyList())) }
    val tm = rememberTextMeasurer()
    val sample = "Он поднялся на колокольню и встречал восход солнца. А площадь постепенно заполнялась горожанами всех сословий. К собору шли пары и целые семьи. Торговцы раскладывали товар, где-то спорили о цене рыбы, мальчишка с корзиной хлеба ловко лавировал между телегами."
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // preview: a few lines of text under the ruler
        Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(16.dp)).background(if (dark) Color(0xFF1E1E20) else Color(0xFFFBF8F1))) {
            Text(sample, Modifier.padding(14.dp), color = if (dark) Color(0xFFD8D4CC) else Color(0xFF1F1F1F), fontSize = 15.sp, lineHeight = 22.sp)
            val lh = with(LocalDensity.current) { 22.sp.toPx() }
            Canvas(Modifier.fillMaxSize()) { drawRuler(cfg, (14.dp.toPx() + lh * (1 + cfg.lines / 2f)) / size.height, lh, dark, tm) }
        }
        Text("Вид", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            RulerStyle.entries.forEach { st -> FilterChip(cfg.style == st, { onChange(cfg.copy(style = st)) }, { Text(st.title) }) }
        }
        Text("Строк в окне: ${cfg.lines}", style = MaterialTheme.typography.labelLarge)
        Slider(cfg.lines.toFloat(), { onChange(cfg.copy(lines = it.roundToInt().coerceIn(1, 5))) }, valueRange = 1f..5f, steps = 3)
        Text("Цвет", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RulerCfg.COLORS.forEach { col ->
                Box(Modifier.size(32.dp).clip(CircleShape).background(Color(col))
                    .border(if (cfg.color == col) 3.dp else 1.dp, if (cfg.color == col) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    .clickable { onChange(cfg.copy(color = col)) })
            }
        }
        Text("Затемнение остального: ${(cfg.dim * 100).roundToInt()}%", style = MaterialTheme.typography.labelLarge)
        Slider(cfg.dim, { onChange(cfg.copy(dim = it)) }, valueRange = 0f..0.8f)
        Text("Скругление углов", style = MaterialTheme.typography.labelLarge)
        Slider(cfg.radius.toFloat(), { onChange(cfg.copy(radius = it.roundToInt())) }, valueRange = 0f..24f)
        if (cfg.style == RulerStyle.FRAME || cfg.style == RulerStyle.UNDERLINE) {
            Text("Толщина линии", style = MaterialTheme.typography.labelLarge)
            Slider(cfg.border.toFloat(), { onChange(cfg.copy(border = it.roundToInt())) }, valueRange = 1f..6f)
        }
        Text("Двигай линейку, потянув за саму полосу или за ручку у края. Двойной тап по строке ставит её туда.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.fillMaxWidth().clickable { onChange(cfg.copy(vol = !cfg.vol)) }, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Кнопки громкости двигают линейку")
                Text("По строке вверх и вниз, с последней строки — на следующую страницу", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(cfg.vol, null)
        }
        Row(Modifier.fillMaxWidth().clickable { onChange(cfg.copy(top = !cfg.top)) }, verticalAlignment = Alignment.CenterVertically) {
            Text("На новой странице — к первой строке", Modifier.weight(1f))
            Switch(cfg.top, null)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Мои стили", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = {
                saved = (listOf(cfg) + saved.filter { it.copy(pos = 0f) != cfg.copy(pos = 0f) }).take(8)
                prefs.edit().putString("list", JSONArray(saved.map { it.json() }).toString()).apply()
            }) { Text("Сохранить этот") }
        }
        if (saved.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(saved) { sv ->
                OutlinedCard(onClick = { onChange(sv.copy(on = true, pos = cfg.pos)) }, border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.width(88.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Canvas(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(8.dp)).background(if (dark) Color(0xFF1E1E20) else Color(0xFFFBF8F1))) {
                            drawRuler(sv, .5f, 10.dp.toPx(), dark, tm)
                        }
                        Text(sv.style.title, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}
