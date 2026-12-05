@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.roundToInt
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.IPlace
import io.github.galis228.materialereader.ai.ITheme
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.data.Wishlist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.*

// ============================ Places: the illustrated map ============================

/** How the map is drawn for a book's setting (the AI tells the setting; the reader can change it). */
private class MapStyle(val key: String, val label: String, val paper: Color, val ink: Color, val street: Color, val main: Color, val minor: Color,
                       val accent: Color, val water: Color?, val walls: Boolean, val grid: Boolean, val dark: Boolean = false)

private val MAP_STYLES = listOf(
    MapStyle("renaissance", "Ренессанс", Color(0xFFF4ECDC), Color(0xFF3E2C10), Color(0xFFE2D5BA), Color(0xFF8D5A00), Color(0xFFA08455), Color(0xFFB3261E), Color(0xFF9CC3D5), true, false),
    MapStyle("medieval", "Средневековье", Color(0xFFEFE3C6), Color(0xFF3B2A14), Color(0xFFDCCBA6), Color(0xFF6E4A1E), Color(0xFF9A7B4F), Color(0xFF8E1F1A), Color(0xFF8FB4C4), true, false),
    MapStyle("ancient", "Античность", Color(0xFFF3E6CB), Color(0xFF4A3520), Color(0xFFE6D2AC), Color(0xFFB0562F), Color(0xFFB99062), Color(0xFF7A3A9A), Color(0xFF7FB2CC), true, false),
    MapStyle("victorian", "XIX век", Color(0xFFE7E2D6), Color(0xFF2E2A26), Color(0xFFCFC7B6), Color(0xFF4E4A6B), Color(0xFF8A8478), Color(0xFF9C2B2B), Color(0xFF9DB0B8), false, true),
    MapStyle("modern", "Наши дни", Color(0xFFEDF0F2), Color(0xFF1F2933), Color(0xFFD5DBE0), Color(0xFF1A73E8), Color(0xFF7B8794), Color(0xFFD93025), Color(0xFFA8CBE8), false, true),
    MapStyle("east", "Восток", Color(0xFFF6EEDF), Color(0xFF33261B), Color(0xFFE5D6BC), Color(0xFFB3261E), Color(0xFFA0805A), Color(0xFF1B5E20), Color(0xFF9CC9C2), true, false),
    MapStyle("fantasy", "Фэнтези", Color(0xFFEFE6CF), Color(0xFF2F2614), Color(0xFFDCCFAE), Color(0xFF4E6B2E), Color(0xFF8E8152), Color(0xFF9A3412), Color(0xFF8DB8CF), false, false),
    MapStyle("space", "Космос", Color(0xFF0E1426), Color(0xFFE3E8F5), Color(0xFF24304F), Color(0xFF5ED3E6), Color(0xFF8894B8), Color(0xFFFFB066), null, false, false, dark = true),
    MapStyle("postapoc", "После катастрофы", Color(0xFFD9CBB0), Color(0xFF2B231A), Color(0xFFC2B190), Color(0xFF8A4B1C), Color(0xFF8C7E62), Color(0xFFB3261E), Color(0xFF8E9A8C), false, true),
)

private fun hashF(s: String, k: Int) = ((s.hashCode() * 31 + k * 977).toLong() and 0xFFFF).toFloat() / 0xFFFF

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(bookId: String, focus: String?, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ai_seen", android.content.Context.MODE_PRIVATE) }
    val bc = rememberBookCtx(bookId)
    var hero by rememberSaveable { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(focus) }
    var sel by remember { mutableStateOf(focus) }
    var fix by remember { mutableStateOf<String?>(null) }
    var styleKey by remember { mutableStateOf(prefs.getString("mapstyle_$bookId", "") ?: "") }
    val look = rememberLook("places")
    ToolScaffold("Карта мест", bc?.let { "«${it.entry.title}» · ${it.intel.places.size} мест" } ?: "", "tool-places", onBack, actions = { LookButton("places", bookId) }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.places.isEmpty()) { IntelEmpty(bookId, "Места появятся, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        val st = MAP_STYLES.firstOrNull { it.key == styleKey.ifBlank { intel.setting } } ?: MAP_STYLES[0]
        val heroes = remember(intel) { intel.places.values.flatMap { it.people }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key } }
        if (look == 0) Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(st.label + if (styleKey.isBlank() && intel.setting.isNotBlank()) " · стиль подобрал ИИ" else "", Modifier.weight(1f),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.Palette, "Стиль карты") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("Как подобрал ИИ") }, onClick = { styleKey = ""; prefs.edit().remove("mapstyle_$bookId").apply(); menu = false },
                        trailingIcon = { if (styleKey.isBlank()) Icon(Icons.Rounded.Check, null) })
                    MAP_STYLES.forEach { m -> DropdownMenuItem(text = { Text(m.label) }, leadingIcon = { Box(Modifier.size(16.dp).background(m.paper, CircleShape).border(3.dp, m.main, CircleShape)) },
                        onClick = { styleKey = m.key; prefs.edit().putString("mapstyle_$bookId", m.key).apply(); menu = false }, trailingIcon = { if (styleKey == m.key) Icon(Icons.Rounded.Check, null) }) }
                }
            }
        }
        LazyRow(contentPadding = PaddingValues(16.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(hero == null, { hero = null }, label = { Text("Все места") }) }
            items(heroes) { h -> FilterChip(hero == h, { hero = if (hero == h) null else h }, label = { Text("Путь: ${h.substringBefore(' ')}") }, leadingIcon = { Avatar(h, groupColor(intel.people[h]?.group ?: ""), 18) }) }
        }
        if (look > 0) {
            Box(Modifier.weight(1f).padding(top = 6.dp)) { PlacesLookBody(look, intel, hero) { open = it } }
            fix?.let { n -> PlaceFixSheet(bookId, intel, n) { fix = null } }
            open?.let { n -> intel.place(n)?.let { p -> PlaceSheet(intel, p, onOpenAt, onOpenTool) { open = null } } }
            return@ToolScaffold
        }
        val places = remember(intel) { intel.places.values.sortedBy { it.units.minOrNull() ?: 0 } }
        val route = remember(hero, places) { hero?.let { h -> places.filter { h in it.people }.map { it.name } } }
        val maxU = places.maxOfOrNull { it.units.size }?.coerceAtLeast(1) ?: 1
        val mainCut = places.map { it.units.size }.sortedDescending().getOrElse(maxOf(0, places.size / 4)) { 1 }
        val measurer = rememberTextMeasurer()
        val kinds = remember(places) { places.map { MapDecor.kindOf(it.name, it.about) } }
        val kindSet = kinds.toSet()
        val old = st.key in setOf("renaissance", "medieval", "ancient", "east", "fantasy", "victorian", "postapoc")
        // a book with a port or the sea gets the sea along the bottom of the map instead of a river through it
        val seaside = st.water != null && (PlaceKind.PORT in kindSet || PlaceKind.SHIP in kindSet || places.any { p -> MapDecor.kindOf(p.name, "") == PlaceKind.WATER && Regex("мор|океан|залив|sea|ocean|bay", RegexOption.IGNORE_CASE).containsMatchIn(p.name) })
        val bookTitle = bc?.entry?.title.orEmpty()
        var zoom by remember { mutableFloatStateOf(1f) }
        var pan by remember { mutableStateOf(Offset.Zero) }
        Box(Modifier.weight(1f).fillMaxWidth().padding(12.dp, 6.dp).clip(RoundedCornerShape(24.dp)).background(st.paper)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val dens = androidx.compose.ui.platform.LocalDensity.current.density
                val w = constraints.maxWidth.toFloat()
                val cols = 3
                val rowH = 112f * dens
                val rows = (places.size + cols - 1) / cols
                val worldH = maxOf(constraints.maxHeight.toFloat(), rows * rowH + (if (seaside) 170f else 90f) * dens)
                // a winding town: three columns, snaking row by row, each pin nudged a little by its name
                val pos = remember(places, w) {
                    places.mapIndexed { i, p ->
                        val row = i / cols; val c = if (row % 2 == 0) i % cols else cols - 1 - i % cols
                        Offset(w * (.2f + .3f * c) + (hashF(p.name, 1) - .5f) * w * .12f, 60f * dens + row * rowH + (hashF(p.name, 2) - .5f) * rowH * .35f)
                    }
                }
                fun world(tap: Offset) = (tap - pan) / zoom
                Canvas(Modifier.fillMaxSize()
                    .pointerInput(Unit) { detectTransformGestures { _, p, z, _ -> zoom = (zoom * z).coerceIn(.6f, 3f); pan = Offset((pan.x + p.x).coerceIn(-w * zoom, w), (pan.y + p.y).coerceIn(-worldH * zoom, size.height.toFloat())) } }
                    .pointerInput(places, pos) {
                        fun hit(t: Offset) = pos.indices.minByOrNull { (pos[it] - world(t)).getDistance() }?.takeIf { (pos[it] - world(t)).getDistance() < 36.dp.toPx() / zoom.coerceAtMost(1f) }
                        detectTapGestures(onDoubleTap = { zoom = 1f; pan = Offset.Zero }, onLongPress = { t -> hit(t)?.let { fix = places[it].name } }) { t ->
                            hit(t)?.let { i -> if (sel == places[i].name) open = places[i].name else sel = places[i].name } ?: run { sel = null }
                        }
                    }) {
                    withTransform({ translate(pan.x, pan.y); scale(zoom, zoom, Offset.Zero) }) {
                        // the ground: style decorations first
                        if (st.dark) repeat(90) { k -> drawCircle(Color.White.copy(alpha = .15f + .5f * hashF("s", k)), (.6f + 1.4f * hashF("r", k)) * dens, Offset(w * hashF("x", k), worldH * hashF("y", k))) }
                        if (st.grid) { var y = 30f * dens; while (y < worldH) { drawLine(st.street, Offset(0f, y), Offset(w, y), 2f * dens); y += 56f * dens }; var x = 24f * dens; while (x < w) { drawLine(st.street, Offset(x, 0f), Offset(x, worldH), 2f * dens); x += 64f * dens } }
                        if (st.walls) drawRoundRect(st.street.copy(alpha = .9f), Offset(14f * dens, 18f * dens), androidx.compose.ui.geometry.Size(w - 28f * dens, worldH - 36f * dens), androidx.compose.ui.geometry.CornerRadius(90f * dens),
                            style = Stroke(3f * dens, cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * dens, 7f * dens))))
                        if (st.key == "fantasy") repeat(14) { k ->
                            val o = Offset(w * hashF("f", k), worldH * hashF("g", k))
                            if (k % 2 == 0) drawCircle(Color(0xFF7E9C5A).copy(alpha = .35f), 10f * dens, o)
                            else drawPath(Path().apply { moveTo(o.x - 12 * dens, o.y + 8 * dens); lineTo(o.x, o.y - 12 * dens); lineTo(o.x + 12 * dens, o.y + 8 * dens); close() }, Color(0xFF9A8B6A).copy(alpha = .45f))
                        }
                        if (st.key == "space") pos.forEachIndexed { i, o -> if (i % 3 == 0) drawCircle(st.street, 46f * dens, o, style = Stroke(1.2f * dens)) }
                        if (old) with(MapDecor) { stains(w, worldH, dens, st.ink) }
                        var band: Float? = null
                        st.water?.let { wc ->
                            if (seaside) with(MapDecor) {
                                val top = sea(w, worldH, dens, wc, st.ink)
                                if (st.key == "fantasy") serpent(Offset(w * .55f, top + 50f * dens), dens, Color(0xFF2E7D6B))
                            } else {
                                val y0 = worldH * .55f
                                band = y0 + 8f * dens
                                val river = Path().apply {
                                    moveTo(-20f, y0); cubicTo(w * .25f, y0 - 40 * dens, w * .5f, y0 + 40 * dens, w + 20f, y0 - 10 * dens)
                                    lineTo(w + 20f, y0 + 22 * dens); cubicTo(w * .5f, y0 + 62 * dens, w * .25f, y0 - 18 * dens, -20f, y0 + 26 * dens); close()
                                }
                                drawPath(river, wc.copy(alpha = .85f))
                                drawPath(river, st.ink.copy(alpha = .25f), style = Stroke(1.2f * dens))
                                // a little island and a bridge where the river is widest
                                drawOval(st.paper, Offset(w * .62f, y0 + 14f * dens), androidx.compose.ui.geometry.Size(36f * dens, 12f * dens))
                                if (PlaceKind.BRIDGE in kindSet || st.key == "victorian") repeat(2) { k ->
                                    val bx = w * (.3f + .4f * k)
                                    drawRect(st.street, Offset(bx - 4f * dens, y0 - 20f * dens), androidx.compose.ui.geometry.Size(8f * dens, 70f * dens))
                                }
                            }
                        }
                        // the landscape of the style in the free ground
                        with(MapDecor) { scenery(st.key, w, if (seaside) worldH - 100f * dens else worldH, dens, pos, band, st.ink, st.accent, kindSet) }
                        // streets between places in the order the book visits them
                        pos.zipWithNext().forEach { (a, b) ->
                            drawPath(Path().apply { moveTo(a.x, a.y); quadraticTo((a.x + b.x) / 2 + (b.y - a.y) * .15f, (a.y + b.y) / 2, b.x, b.y) }, st.street, style = Stroke(5f * dens, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                        // the hero's path: a dotted line through their places
                        route?.mapNotNull { n -> places.indexOfFirst { it.name == n }.takeIf { it >= 0 }?.let { pos[it] } }?.takeIf { it.size > 1 }?.let { pts ->
                            val hc = groupColor(intel.people[hero]?.group ?: "")
                            drawPath(Path().apply { moveTo(pts[0].x, pts[0].y); pts.drop(1).forEach { lineTo(it.x, it.y) } }, hc,
                                style = Stroke(4f * dens, cap = androidx.compose.ui.graphics.StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 9f * dens))))
                        }
                        // pins: a drop with the order of appearance; the selected one gets a ring
                        places.forEachIndexed { i, p ->
                            val o = pos[i]
                            val main = p.units.size >= mainCut
                            val on = route == null || p.name in route
                            val s = (if (main) 1.15f else .9f) * (1f + .25f * p.units.size / maxU) * dens
                            val col = when { p.name == sel -> st.accent; main -> st.main; else -> st.minor }.let { if (on) it else it.copy(alpha = .3f) }
                            if (p.name == sel) drawCircle(st.accent, 22f * s, o + Offset(0f, -18f * s), style = Stroke(2.5f * dens))
                            val drop = Path().apply {
                                moveTo(o.x, o.y); cubicTo(o.x - 6 * s, o.y - 10 * s, o.x - 13 * s, o.y - 14 * s, o.x - 13 * s, o.y - 22 * s)
                                arcTo(androidx.compose.ui.geometry.Rect(o.x - 13 * s, o.y - 35 * s, o.x + 13 * s, o.y - 9 * s), 180f, 180f, false)
                                cubicTo(o.x + 13 * s, o.y - 14 * s, o.x + 6 * s, o.y - 10 * s, o.x, o.y); close()
                            }
                            drawPath(drop, col); drawPath(drop, Color.White.copy(alpha = if (on) 1f else .4f), style = Stroke(2f * dens))
                            val k = kinds[i]
                            if (k != PlaceKind.NONE) {
                                // the kind of place inside the pin, the order of appearance in a small badge
                                with(MapDecor) { placeIcon(k, o + Offset(0f, -22f * s), 9f * s, Color.White.copy(alpha = if (on) 1f else .5f)) }
                                val bc0 = o + Offset(10f * s, -32f * s)
                                drawCircle(st.paper, 7.5f * dens, bc0); drawCircle(col, 7.5f * dens, bc0, style = Stroke(1.5f * dens))
                                val num = measurer.measure("${i + 1}", TextStyle(color = st.ink, fontSize = 9.sp, fontWeight = FontWeight.Bold))
                                drawText(num, topLeft = bc0 - Offset(num.size.width / 2f, num.size.height / 2f))
                            } else {
                                val num = measurer.measure("${i + 1}", TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                                drawText(num, topLeft = o + Offset(-num.size.width / 2f, -22f * s - num.size.height / 2f))
                            }
                            val tl = measurer.measure(IntelRulesCap(p.name), TextStyle(fontSize = if (main) 12.sp else 11.sp, fontFamily = FontFamily.Serif,
                                fontWeight = if (main) FontWeight.Bold else FontWeight.Medium, color = st.ink.copy(alpha = if (on) 1f else .4f), textAlign = TextAlign.Center,
                                shadow = androidx.compose.ui.graphics.Shadow(st.paper, blurRadius = 6f)),
                                maxLines = 2, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (w * .3f).toInt()))
                            val lx = (o.x - tl.size.width / 2f).coerceIn(4f, maxOf(4f, w - tl.size.width - 4f))
                            // the main places get a label in a little frame, like on an old map
                            if (main && on) {
                                drawRoundRect(st.paper.copy(alpha = .9f), Offset(lx - 5f * dens, o.y + 2f * dens), androidx.compose.ui.geometry.Size(tl.size.width + 10f * dens, tl.size.height + 4f * dens), androidx.compose.ui.geometry.CornerRadius(4f * dens))
                                drawRoundRect(st.ink.copy(alpha = .45f), Offset(lx - 5f * dens, o.y + 2f * dens), androidx.compose.ui.geometry.Size(tl.size.width + 10f * dens, tl.size.height + 4f * dens), androidx.compose.ui.geometry.CornerRadius(4f * dens), style = Stroke(1f * dens))
                            }
                            drawText(tl, topLeft = Offset(lx, o.y + 4f * dens))
                        }
                    }
                    // the dress of the map: frame, wind rose, the title in a cartouche, a scale bar
                    with(MapDecor) {
                        if (old) frame(st.ink, dens)
                        windRose(Offset(size.width - 34.dp.toPx(), 36.dp.toPx()), 20.dp.toPx(), st.ink, st.accent, st.paper)
                        if (bookTitle.isNotBlank()) {
                            val tt = measurer.measure(bookTitle, TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Serif, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic, fontWeight = FontWeight.SemiBold, color = st.ink),
                                maxLines = 1, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (size.width * .55f).toInt()))
                            val r = androidx.compose.ui.geometry.Rect(Offset(22.dp.toPx(), 18.dp.toPx()), androidx.compose.ui.geometry.Size(tt.size.width + 24.dp.toPx(), tt.size.height + 10.dp.toPx()))
                            cartouche(r, st.paper, st.ink, dens)
                            drawText(tt, topLeft = Offset(r.left + 12.dp.toPx(), r.top + 5.dp.toPx()))
                        }
                        scaleBar(Offset(20.dp.toPx(), size.height - 22.dp.toPx()), dens, st.ink)
                    }
                }
            }
            // the place card over the map
            sel?.let { n -> intel.place(n) }?.let { p ->
                val i = places.indexOfFirst { it.name == p.name }
                Surface(onClick = { open = p.name }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(10.dp), shape = RoundedCornerShape(16.dp),
                    color = (if (st.dark) Color(0xFF1B2440) else Color.White).copy(alpha = .94f)) {
                    Row(Modifier.padding(10.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(40.dp).background(st.accent, RoundedCornerShape(12.dp)), Alignment.Center) { Text("${i + 1}", color = Color.White, fontWeight = FontWeight.Bold) }
                        Column(Modifier.padding(start = 10.dp).weight(1f)) {
                            Text(IntelRulesCap(p.name), fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, color = st.ink)
                            Text(listOfNotNull(p.units.minOrNull()?.let { intel.units.getOrNull(it)?.title }, p.about.takeIf { it.isNotBlank() }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = st.ink.copy(alpha = .7f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Подробнее", tint = st.ink.copy(alpha = .7f))
                    }
                }
            }
        }
        Text("Цифры — порядок появления в книге. Тап — выбрать, ещё тап — подробно, долгое нажатие — исправить.", Modifier.padding(16.dp, 0.dp, 16.dp, 10.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        fix?.let { n -> PlaceFixSheet(bookId, intel, n) { fix = null } }
        open?.let { n -> intel.place(n)?.let { p -> PlaceSheet(intel, p, onOpenAt, onOpenTool) { open = null } } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceSheet(intel: Intel, p: IPlace, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    CloseableSheet(onDismiss) {
        Text(IntelRulesCap(p.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (p.aliases.isNotEmpty()) Text("Ещё: " + p.aliases.take(4).joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(p.about, Modifier.padding(top = 6.dp))
        if (p.people.isNotEmpty()) {
            Text("Кто здесь бывает", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { p.people.forEach { n -> AssistChip(onClick = { onDismiss(); onOpenTool("map", n) }, label = { Text(n) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) } }
        }
        Text("Где в книге", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { p.units.sorted().take(16).forEach { u -> SuggestionChip(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, label = { Text(intel.units.getOrNull(u)?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) }) } }
        if (intel.entry(p.name) != null) TextButton(onClick = { onDismiss(); onOpenTool("ref", p.name) }) { Text("Статья в справочнике") }
    }
}

// ============================ Themes ============================

/** How the comparison chart looks; kept between visits. */
private data class ThemeCfg(val type: String = "hills", val smooth: Int = 2, val fill: Boolean = true, val width: Float = 2.6f,
                            val peaks: Boolean = true, val grid: Boolean = true, val names: Boolean = false, val height: Int = 150) {
    fun json() = JSONObject().put("type", type).put("smooth", smooth).put("fill", fill).put("width", width.toDouble())
        .put("peaks", peaks).put("grid", grid).put("names", names).put("height", height).toString()
    companion object {
        fun of(s: String?) = runCatching { JSONObject(s!!).let { o -> ThemeCfg(o.optString("type", "hills"), o.optInt("smooth", 2), o.optBoolean("fill", true),
            o.optDouble("width", 2.6).toFloat(), o.optBoolean("peaks", true), o.optBoolean("grid", true), o.optBoolean("names"), o.optInt("height", 150)) } }.getOrDefault(ThemeCfg())
        val PRESETS = listOf(
            "Холмы" to ThemeCfg("hills", 2, true, 2.6f, true, true, false),
            "Линии" to ThemeCfg("lines", 1, false, 2.2f, true, true, false),
            "Столбики" to ThemeCfg("bars", 0, false, 2f, false, true, false),
            "Тепловая" to ThemeCfg("heat", 0, false, 2f, false, false, true),
            "Подписи" to ThemeCfg("lines", 2, false, 3f, true, false, true),
        )
    }
}

private val THEME_PALETTE = listOf(0xFFB39DFF, 0xFFFFB066, 0xFF5ED3B6, 0xFFFF8FB1, 0xFF7FC4FF, 0xFFE6D36B, 0xFFFF7A6B, 0xFF9BE07A, 0xFFC78BFF, 0xFF6BE0E0, 0xFFFFC2E6, 0xFFB0B8C8).map { Color(it) }

/** 0..3 → words; «главная в части» when it leads that part. */
private fun themeWord(v: Int, top: Boolean) = if (v >= 3 && top) "главная в части" else listOf("не встречается", "мельком", "заметна", "важна").getOrElse(v.coerceIn(0, 3)) { "" }

private fun blurSeries(v: List<Float>, times: Int): List<Float> {
    var a = v
    repeat(times) { a = a.indices.map { i -> ((a.getOrElse(i - 1) { 0f }) + 2 * a[i] + (a.getOrElse(i + 1) { 0f })) / 4f } }
    // keep the shape's height: scale so the peak stays where it was
    val m0 = v.maxOrNull() ?: 0f; val m1 = a.maxOrNull() ?: 0f
    return if (m1 > 0f) a.map { it * m0 / m1 } else a
}

/** Themes and motifs: how important each is part by part, with the moments where it appears; any number can be compared. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemesScreen(bookId: String, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ai_seen", android.content.Context.MODE_PRIVATE) }
    val bc = rememberBookCtx(bookId)
    var motifs by rememberSaveable { mutableStateOf(false) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf(listOf<String>()) }
    var colorOf by remember { mutableStateOf(mapOf<String, Int>()) }
    var open by remember { mutableStateOf<String?>(null) }
    var expanded by remember { mutableStateOf(setOf<String>()) }
    var cfg by remember { mutableStateOf(ThemeCfg.of(prefs.getString("themes.cfg", null))) }
    var cfgOpen by remember { mutableStateOf(false) }
    var focus by remember { mutableStateOf<String?>(null) }
    var chartOpen by rememberSaveable { mutableStateOf(true) }
    val look = rememberLook("themes")
    ToolScaffold("Темы и мотивы", bc?.let { "«${it.entry.title}»" } ?: "", "tool-themes", onBack, actions = { LookButton("themes", bookId) }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.themes.isEmpty()) { IntelEmpty(bookId, "Темы проявятся, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
        val parts = last + 1
        // which theme leads each part
        val leader = remember(intel.themes.size, last) { (0..last).map { u -> intel.themes.values.maxByOrNull { it.weight[u] ?: 0 }?.takeIf { (it.weight[u] ?: 0) > 0 }?.name } }
        fun col(n: String) = THEME_PALETTE[(colorOf[n] ?: 0) % THEME_PALETTE.size]
        fun toggle(n: String) {
            if (n in picked) { picked = picked - n; if (focus == n) focus = null }
            else { val used = picked.mapNotNull { colorOf[it] }.toSet(); colorOf = colorOf + (n to (THEME_PALETTE.indices.firstOrNull { it !in used } ?: picked.size)); picked = picked + n }
        }
        LaunchedEffect(intel.themes.size) {
            if (picked.isEmpty()) intel.themes.values.filter { !it.motif }.sortedByDescending { it.weight.values.sum() }.take(2).forEach { toggle(it.name) }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp, 6.dp)) {
            SegmentedButton(!motifs, { motifs = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Темы") }
            SegmentedButton(motifs, { motifs = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Образы-мотивы") }
        }
        if (look > 0) {
            Box(Modifier.weight(1f)) { ThemesLookBody(look, intel, last, { open = it }, motifs) }
            open?.let { n -> intel.themes[n]?.let { t -> ThemeSheet(intel, t, onOpenAt, onOpenTool) { open = null } } }
            return@ToolScaffold
        }
        if (picked.isNotEmpty()) Surface(Modifier.fillMaxWidth().padding(16.dp, 4.dp), shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(14.dp, 10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Сравнение · ${picked.size}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                    IconButton(onClick = { cfgOpen = true }) { Icon(Icons.Rounded.Tune, "Вид графика") }
                    IconButton(onClick = { picked = emptyList(); focus = null }) { Icon(Icons.Rounded.Close, "Сбросить сравнение") }
                    IconButton(onClick = { chartOpen = !chartOpen }) { Icon(if (chartOpen) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, if (chartOpen) "Свернуть" else "Развернуть") }
                }
                // one row that scrolls; a tap brings a theme forward on the chart, ✕ takes it away
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(picked, key = { it }) { n -> InputChip(focus == n, { focus = if (focus == n) null else n }, { Text(IntelRulesCap(n)) }, leadingIcon = { Box(Modifier.size(10.dp).background(col(n), CircleShape)) },
                        trailingIcon = { Icon(Icons.Rounded.Close, "Убрать", Modifier.size(18.dp).clip(CircleShape).then(Modifier.clickableNoRipple { toggle(n) })) }) }
                }
                AnimatedVisibility(chartOpen) { Column {
                var hover by remember { mutableStateOf<Int?>(null) }
                LaunchedEffect(hover) { if (hover != null) { kotlinx.coroutines.delay(2500); hover = null } }
                val series = picked.mapNotNull { n -> intel.themes[n]?.let { t -> n to (0..last).map { (t.weight[it] ?: 0).toFloat() } } }
                ThemeChart(series.map { (n, v) -> Triple(IntelRulesCap(n), col(n).copy(alpha = if (focus == null || focus == n) 1f else .22f), v) }.sortedBy { if (it.first == focus?.let(::IntelRulesCap)) 1 else 0 }, cfg, hover, Modifier.fillMaxWidth().height(cfg.height.dp).padding(top = 6.dp)
                    .pointerInput(parts) { detectTapGestures { o -> hover = if (parts <= 1) 0 else (o.x / size.width * (parts - 1)).roundToInt().coerceIn(0, last) } }
                    .pointerInput(parts) { detectHorizontalDragGestures { ch, _ -> hover = if (parts <= 1) 0 else (ch.position.x / size.width * (parts - 1)).roundToInt().coerceIn(0, last) } })
                hover?.let { h ->
                    Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Text(intel.units.getOrNull(h)?.title ?: "", fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            series.forEach { (n, v) -> Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(8.dp).background(col(n), CircleShape)); Text("  " + IntelRulesCap(n), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text(themeWord(v[h].toInt(), leader.getOrNull(h) == n), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } }
                        }
                    }
                } ?: Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Text(intel.units.firstOrNull()?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(intel.units.getOrNull(last)?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                }
                themeInsight(intel, series.filter { focus == null || it.first == focus }, last).forEach { line ->
                    Text(line, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                }
                } }
            }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp, 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("По книге", "Важнее", "А–Я").forEachIndexed { i, l -> FilterChip(sort == i, { sort = i }, { Text(l) }) }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val base = intel.themes.values.filter { it.motif == motifs }
            val shown = when (sort) {
                1 -> base.sortedByDescending { it.weight.values.sum() }
                2 -> base.sortedBy { it.name.lowercase() }
                else -> base.sortedBy { t -> t.weight.filterValues { it > 0 }.keys.minOrNull() ?: Int.MAX_VALUE }
            }
            if (shown.isEmpty()) item {
                Text(if (motifs) "Повторяющихся образов (предметов, символов) пока не найдено." else "Тем пока не найдено — они появятся по мере чтения.",
                    Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.name }) { t ->
                val sel = t.name in picked
                val c = if (sel) col(t.name) else MaterialTheme.colorScheme.outline
                val cnt = (0..last).count { (t.weight[it] ?: 0) > 0 }
                OutlinedCard(onClick = { expanded = if (t.name in expanded) expanded - t.name else expanded + t.name }, Modifier.fillMaxWidth().animateItem(),
                    border = BorderStroke(if (sel) 2.dp else 1.dp, if (sel) c else MaterialTheme.colorScheme.outlineVariant)) {
                    Row(Modifier.height(IntrinsicSize.Min)) {
                        Box(Modifier.width(5.dp).fillMaxHeight().background(if (sel) c else Color.Transparent))
                        Column(Modifier.padding(12.dp).weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(IntelRulesCap(t.name), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Checkbox(sel, { toggle(t.name) }, colors = CheckboxDefaults.colors(checkedColor = c))
                            }
                            Text(t.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            ThemeChart(listOf(Triple("", if (sel) c else MaterialTheme.colorScheme.primary, (0..last).map { (t.weight[it] ?: 0).toFloat() })),
                                cfg.copy(names = false, peaks = false, grid = false, type = if (cfg.type == "heat") "bars" else cfg.type), null, Modifier.fillMaxWidth().height(34.dp).padding(top = 6.dp))
                            Text("есть в $cnt из $parts ${plural(parts, "части", "частей", "частей")}", Modifier.padding(top = 2.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            AnimatedVisibility(t.name in expanded) {
                                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    t.moments.sortedBy { it.first }.take(6).forEach { (u, m) ->
                                        Surface(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(10.dp)) {
                                                Text(intel.units.getOrNull(u)?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(IntelRulesCap(m), style = MaterialTheme.typography.bodyMedium)
                                            }
                                        }
                                    }
                                    TextButton(onClick = { open = t.name }) { Text("Все места и герои") }
                                }
                            }
                        }
                    }
                }
            }
        }
        open?.let { n -> intel.themes[n]?.let { t -> ThemeSheet(intel, t, onOpenAt, onOpenTool) { open = null } } }
        if (cfgOpen) ThemeCfgSheet(cfg, { cfg = it; prefs.edit().putString("themes.cfg", it.json()).apply() }) { cfgOpen = false }
    }
}

private fun plural(n: Int, one: String, few: String, many: String) = when { n % 10 == 1 && n % 100 != 11 -> one; n % 10 in 2..4 && n % 100 !in 12..14 -> few; else -> many }

/** A part's title for a sentence: no quotes of its own, cut at a word, not in the middle of one. */
private fun shortTitle(t: String?, max: Int = 34): String {
    val s = (t ?: "").trim().trim('«', '»', '"', '\'', '„', '“', '”').replace(Regex("[«»\"]"), "").trim()
    if (s.length <= max) return s
    val cut = s.take(max).substringBeforeLast(' ').trimEnd(',', '.', ':', ';', '—', '-', ' ')
    return (if (cut.length >= max / 2) cut else s.take(max)) + "…"
}

/** Short lines about the picked themes: where each is strongest (a few at most) and where they meet. */
private fun themeInsight(intel: Intel, series: List<Pair<String, List<Float>>>, last: Int): List<String> {
    if (series.isEmpty()) return emptyList()
    val lines = series.take(4).map { (n, v) -> val i = v.indices.maxByOrNull { v[it] } ?: 0; "${IntelRulesCap(n)} — сильнее всего в «${shortTitle(intel.units.getOrNull(i)?.title)}»" }.toMutableList()
    if (series.size > 4) lines += "…и ещё ${series.size - 4} — нажми на тему, чтобы выделить её"
    if (series.size < 2) return lines
    var best: Triple<String, String, Int>? = null; var bestV = 0f
    for (a in series.indices) for (b in a + 1 until series.size) for (u in 0..last) {
        val m = minOf(series[a].second[u], series[b].second[u])
        if (m >= 2f && m > bestV) { bestV = m; best = Triple(series[a].first, series[b].first, u) }
    }
    lines += best?.let { (a, b, u) -> "Пересекаются в «${shortTitle(intel.units.getOrNull(u)?.title)}»: ${a.lowercase()} и ${b.lowercase()}" }
        ?: "Вместе не пересекаются — сменяют друг друга"
    return lines
}

@Composable
private fun ThemeChart(series: List<Triple<String, Color, List<Float>>>, cfg: ThemeCfg, hover: Int?, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val gridC = MaterialTheme.colorScheme.outlineVariant
    val onC = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier) {
        val n = series.firstOrNull()?.third?.size ?: return@Canvas
        val top = if (cfg.names) 18.dp.toPx() else 8.dp.toPx()
        // while a chart opens or folds it can be only a few pixels tall: nothing to draw yet
        if (n == 0 || size.height < top + 8.dp.toPx() || size.width < 16.dp.toPx()) return@Canvas
        val h = size.height - top - 2.dp.toPx()
        val side = 6.dp.toPx(); val w = size.width - side * 2
        fun X(i: Float) = if (n <= 1) size.width / 2 else side + w * i / (n - 1)
        fun Y(v: Float) = top + h * (1 - v / 3f)
        if (cfg.grid) (1..3).forEach { g -> drawLine(gridC, Offset(0f, Y(g.toFloat())), Offset(size.width, Y(g.toFloat())), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))) }
        when (cfg.type) {
            "bars" -> {
                val slot = size.width / n; val bw = slot * .8f / series.size
                series.forEachIndexed { si, (_, c, v) -> v.forEachIndexed { i, x ->
                    val l = i * slot + slot * .1f + si * bw
                    if (x > 0) drawRoundRect(c, Offset(l, Y(x)), androidx.compose.ui.geometry.Size(bw * .85f, size.height - Y(x)), androidx.compose.ui.geometry.CornerRadius(3f))
                    else drawRect(c.copy(alpha = .15f), Offset(l, size.height - 2f), androidx.compose.ui.geometry.Size(bw * .85f, 2f))
                } }
            }
            "heat" -> {
                val rowH = (size.height / series.size).coerceAtMost(28.dp.toPx()); val cw = size.width / n
                series.forEachIndexed { si, (name, c, v) ->
                    v.forEachIndexed { i, x -> drawRoundRect(c.copy(alpha = .08f + .3f * x), Offset(i * cw + 1, si * rowH + 1), androidx.compose.ui.geometry.Size(cw - 2, rowH - 2), androidx.compose.ui.geometry.CornerRadius(4f)) }
                    if (cfg.names && name.isNotEmpty()) drawText(tm, name, Offset(4f, si * rowH + 3), TextStyle(fontSize = 10.sp, color = onC, fontWeight = FontWeight.Bold))
                }
            }
            else -> series.forEach { (name, c, raw) ->
                val v = blurSeries(raw, cfg.smooth)
                // virtual zero points on both sides so the hills start and end on the ground
                val pts = listOf(Offset(X(-1f), Y(0f))) + v.mapIndexed { i, y -> Offset(X(i.toFloat()), Y(y)) } + Offset(X(n.toFloat()), Y(0f))
                val p = Path().apply {
                    moveTo(pts[0].x, pts[0].y)
                    for (i in 0 until pts.size - 1) {
                        if (cfg.smooth == 0) lineTo(pts[i + 1].x, pts[i + 1].y) else {
                            val p0 = pts.getOrElse(i - 1) { pts[i] }; val p1 = pts[i]; val p2 = pts[i + 1]; val p3 = pts.getOrElse(i + 2) { p2 }
                            cubicTo(p1.x + (p2.x - p0.x) / 6, (p1.y + (p2.y - p0.y) / 6).coerceIn(2f, maxOf(2f, Y(0f))), p2.x - (p3.x - p1.x) / 6, (p2.y - (p3.y - p1.y) / 6).coerceIn(2f, maxOf(2f, Y(0f))), p2.x, p2.y)
                        }
                    }
                }
                clipRect {
                    if (cfg.fill || cfg.type == "hills") drawPath(Path().apply { addPath(p); lineTo(X(n.toFloat()), size.height); lineTo(X(-1f), size.height); close() },
                        Brush.verticalGradient(listOf(c.copy(alpha = .45f), c.copy(alpha = .03f)), top, size.height))
                    drawPath(p, c, style = Stroke(cfg.width.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
                }
                val pi = v.indices.maxByOrNull { v[it] } ?: 0
                if (cfg.peaks && v[pi] > 0) drawCircle(c, 4.dp.toPx(), Offset(X(pi.toFloat()), Y(v[pi])))
                if (cfg.names && name.isNotEmpty() && v[pi] > 0) {
                    val l = tm.measure(name, TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold))
                    drawText(l, c, Offset((X(pi.toFloat()) - l.size.width / 2).coerceIn(0f, maxOf(0f, size.width - l.size.width)), (Y(v[pi]) - l.size.height - 3).coerceAtLeast(0f)))
                }
            }
        }
        hover?.let { hv -> val x = if (cfg.type == "bars" || cfg.type == "heat") (hv + .5f) * size.width / n else X(hv.toFloat()); drawLine(onC, Offset(x, 0f), Offset(x, size.height), 1.5f) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCfgSheet(cfg: ThemeCfg, onChange: (ThemeCfg) -> Unit, onDismiss: () -> Unit) {
    var d by remember { mutableStateOf(cfg) }
    val demo = listOf(Triple("тема", THEME_PALETTE[0], listOf(0f, 1f, 3f, 2f, 3f, 1f, 0f, 2f, 3f, 1f)), Triple("образ", THEME_PALETTE[1], listOf(1f, 2f, 0f, 1f, 2f, 3f, 2f, 1f, 0f, 2f)))
    CloseableSheet(onDismiss) {
        Text("Вид графика", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            ThemeChart(demo, d, null, Modifier.fillMaxWidth().height(d.height.dp.coerceAtMost(150.dp)).padding(12.dp))
        }
        LazyRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(ThemeCfg.PRESETS) { (n, p) ->
                val on = p.copy(height = d.height) == d
                OutlinedCard(onClick = { d = p.copy(height = d.height) }, border = BorderStroke(if (on) 2.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.width(92.dp).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        ThemeChart(demo.take(if (p.type == "heat") 2 else 1), p.copy(names = false, grid = false, peaks = false), null, Modifier.fillMaxWidth().height(36.dp))
                        Text(n, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
        Text("Тип", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("hills" to "Холмы", "lines" to "Линии", "bars" to "Столбики", "heat" to "Тепловая").forEach { (k, l) -> FilterChip(d.type == k, { d = d.copy(type = k) }, { Text(l) }) }
        }
        Text("Сглаживание", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Нет", "Слабое", "Среднее", "Сильное").forEachIndexed { i, l -> FilterChip(d.smooth == i, { d = d.copy(smooth = i) }, { Text(l) }) }
        }
        Text("Толщина линии", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge)
        Slider(d.width, { d = d.copy(width = it) }, valueRange = 1f..5f)
        Text("Высота", style = MaterialTheme.typography.labelLarge)
        Slider(d.height.toFloat(), { d = d.copy(height = it.roundToInt()) }, valueRange = 90f..260f)
        listOf(Triple("Заливка под линией", d.fill) { v: Boolean -> d = d.copy(fill = v) }, Triple("Точки пиков", d.peaks) { v: Boolean -> d = d.copy(peaks = v) },
            Triple("Сетка", d.grid) { v: Boolean -> d = d.copy(grid = v) }, Triple("Подписи тем", d.names) { v: Boolean -> d = d.copy(names = v) }).forEach { (l, v, set) ->
            Row(Modifier.fillMaxWidth().clickableNoRipple { set(!v) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) { Text(l, Modifier.weight(1f)); Switch(v, set) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = { d = ThemeCfg() }) { Text("Сбросить") }
            Button(onClick = { onChange(d); onDismiss() }) { Text("Готово") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSheet(intel: Intel, t: ITheme, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    CloseableSheet(onDismiss) {
        Text(IntelRulesCap(t.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (t.motif) "Образ-мотив" else "Тема", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(t.desc, Modifier.padding(top = 6.dp))
        Text("Где встречается", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            t.moments.sortedBy { it.first }.forEach { (u, m) ->
                Surface(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(intel.units.getOrNull(u)?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(IntelRulesCap(m), style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "К месту в книге", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (t.people.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.people.filter { intel.people[it]?.minor != true }.forEach { n -> AssistChip(onClick = { onDismiss(); onOpenTool("map", n) }, label = { Text(n) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) }
        }
    }
}

// ============================ AI-made pages, cached per book ============================

/** A JSON answer the AI made once for a book (poster, similar books); remade on demand. */
@Composable
private fun rememberAiJson(bookId: String, kind: String, task: AiTask, prompt: (Intel) -> Pair<String, String>?, intel: Intel?): AiJsonState {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(bookId, kind) { File(File(ctx.filesDir, "intel").apply { mkdirs() }, "$bookId.$kind.json") }
    val st = remember(bookId, kind) { AiJsonState() }
    LaunchedEffect(file) { st.json = withContext(Dispatchers.IO) { runCatching { JSONObject(file.readText()) }.getOrNull() } ; st.loaded = true }
    st.make = make@{
        val i = intel ?: return@make
        val (sys, user) = prompt(i) ?: run { st.error = "Пока мало прочитано"; return@make }
        st.busy = true; st.error = null
        scope.launch {
            try {
                val raw = Ai.get(ctx).completeFor(task, sys, user, maxOut = 1200)
                val o = raw.substring(raw.indexOf('{').coerceAtLeast(0), (raw.lastIndexOf('}') + 1).coerceAtLeast(0)).let { JSONObject(it) }
                withContext(Dispatchers.IO) { File(file.path + ".tmp").apply { writeText(o.toString()); renameTo(file) } }
                st.json = o
            } catch (e: CancellationException) { throw e } catch (e: Exception) { st.error = "Не получилось: ${e.message ?: "ответ не разобран"}" }
            st.busy = false
        }
    }
    return st
}

private class AiJsonState {
    var json by mutableStateOf<JSONObject?>(null)
    var loaded by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var make: () -> Unit = {}
}

private fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

// ============================ Plot poster ============================

@Composable
fun PlotScreen(bookId: String, onBack: () -> Unit, onOpenAt: (Int) -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bc = rememberBookCtx(bookId)
    val st = rememberAiJson(bookId, "plot", AiTask.PLOT, { i ->
        val lines = i.recaps.values.sortedBy { it.unit }.joinToString("\n") { "${i.units.getOrNull(it.unit)?.title}: ${it.line}" }
        if (lines.isBlank()) null else
            "Ты делаешь постер сюжета книги по краткому пересказу прочитанного. Без спойлеров дальше прочитанного. Отвечай одним JSON без markdown." to
                "Книга: «${bc?.entry?.title}», ${bc?.entry?.author}.\nПересказ по частям:\n$lines\n\n" +
                "JSON: {\"logline\":\"суть в одном предложении\",\"acts\":[{\"t\":\"название акта, 1–3 слова\",\"d\":\"что в нём, одна фраза\"}] (3–5 актов),\"stakes\":\"что на кону\",\"question\":\"главный открытый вопрос\",\"mood\":\"настроение книги, 2–3 слова\"}"
    }, bc?.intel)
    val layer = rememberGraphicsLayer()
    val look = rememberLook("plot")
    ToolScaffold("Сюжет одним экраном", bc?.entry?.title ?: "", "tool-plot", onBack, actions = {
        LookButton("plot", bookId)
        if (look == 0) IconButton(onClick = st.make, enabled = !st.busy) { Icon(Icons.Rounded.Refresh, "Обновить") }
        if (look == 0) IconButton(enabled = st.json != null, onClick = { scope.launch { val ok = runCatching { saveImage(ctx, layer.toImageBitmap().asAndroidBitmap(), "syuzhet") }.isSuccess; toast(ctx, if (ok) "Постер сохранён в «Изображения»" else "Не удалось сохранить") } }) { Icon(Icons.Rounded.Download, "Сохранить картинкой") }
    }) {
        if (bc == null || !st.loaded) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        if (bc.intel.recaps.isEmpty()) { IntelEmpty(bookId, "Постер соберётся из пересказов — сначала ИИ должен прочитать книгу до твоего места."); return@ToolScaffold }
        if (look > 0) { PlotLookBody(look, bc.intel, onOpenAt); return@ToolScaffold }
        val o = st.json
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            st.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (o == null) {
                Text("Вся прочитанная история на одном листе: суть, акты, что на кону.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                if (st.busy) CircularProgressIndicator() else Button(onClick = st.make) { Text("Собрать постер") }
                return@Column
            }
            val people = bc.intel.people.values.sortedByDescending { it.mentions }.take(5)
            Column(Modifier.fillMaxWidth().drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                .clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1D1B33), Color(0xFF3B2F5E), Color(0xFF6B3F5E)))).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(o.optString("mood").uppercase(), color = Color(0xFFFFD8A8), style = MaterialTheme.typography.labelMedium, letterSpacing = 3.sp)
                Text(bc.entry.title, color = Color.White, fontFamily = FontFamily.Serif, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 34.sp, modifier = Modifier.padding(top = 6.dp))
                Text(bc.entry.author, color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
                Text(o.optString("logline"), color = Color.White, fontFamily = FontFamily.Serif, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) { people.forEach { Avatar(it.name, groupColor(it.group), 40) } }
                Text(people.joinToString(" · ") { it.name.substringBefore(' ') }, color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                o.optJSONArray("acts").objs().forEachIndexed { i, a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text("${i + 1}", color = Color(0xFFFFD8A8), fontSize = 24.sp, fontFamily = FontFamily.Serif, modifier = Modifier.width(30.dp))
                        Column { Text(a.optString("t"), color = Color.White, fontWeight = FontWeight.Bold); Text(a.optString("d"), color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall) }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = .2f))
                Text("НА КОНУ", color = Color(0xFFFFD8A8), style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
                Text(o.optString("stakes"), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Text("?  " + o.optString("question"), color = Color.White, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Text("прочитано до: ${bc.intel.units.lastOrNull { it.doneTo > it.start }?.title ?: ""}", color = Color.White.copy(alpha = .5f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
}

// ============================ Similar books ============================

@Composable
fun SimilarScreen(bookId: String, onBack: () -> Unit, onFind: (String) -> Unit) {
    val ctx = LocalContext.current
    val bc = rememberBookCtx(bookId)
    val wishes by remember { Wishlist.get(ctx) }.all.collectAsState()
    var mood by rememberSaveable { mutableStateOf("like") }
    val st = rememberAiJson(bookId, "similar-$mood", AiTask.SIMILAR, { i ->
        val themes = i.themes.values.sortedByDescending { it.weight.values.sum() }.take(6).joinToString { it.name }
        val ask = when (mood) { "lighter" -> "похожие, но легче и короче"; "deeper" -> "похожие, но глубже и сложнее"; "classic" -> "классика, вышедшая из общественного достояния"; else -> "самые похожие по настроению и темам" }
        "Ты подбираешь книги читателю. Только реально существующие книги. Отвечай одним JSON без markdown." to
            "Сейчас читаю: «${bc?.entry?.title}», ${bc?.entry?.author}. Темы: $themes.\nНужно: $ask.\n" +
            "JSON: {\"books\":[{\"t\":\"название\",\"a\":\"автор\",\"why\":\"чем похожа, одна фраза\",\"share\":[\"что общего, 1–3 слова\"] (2–4 пункта),\"match\":число 0–100 — насколько похожа}]} — 6 книг, не этого автора."
    }, bc?.intel)
    LaunchedEffect(st.loaded, mood) { if (st.loaded && st.json == null && !st.busy && bc != null) st.make() }
    val look = rememberLook("similar")
    ToolScaffold("Похожие книги", bc?.entry?.title ?: "", "tool-similar", onBack, actions = {
        LookButton("similar", bookId)
        IconButton(onClick = st.make, enabled = !st.busy) { Icon(Icons.Rounded.Refresh, "Другие") }
    }) {
        LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("like" to "Похожие", "lighter" to "Полегче", "deeper" to "Поглубже", "classic" to "Классика бесплатно")) { (k, l) -> FilterChip(mood == k, { mood = k }, label = { Text(l) }) }
        }
        st.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        if (st.busy && st.json == null) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }
        val books = st.json?.optJSONArray("books").objs()
        fun wishId(b: JSONObject) = "ai:" + (b.optString("t") + "|" + b.optString("a")).lowercase()
        if (look > 0) {
            SimilarLookBody(look, books, { b -> wishes.any { it.id == wishId(b) } }, { b -> onFind("${b.optString("t")} ${b.optString("a")}".trim()) }) { b ->
                val w = Wishlist.get(ctx); if (wishes.any { it.id == wishId(b) }) w.remove(wishId(b)) else w.addByName(b.optString("t"), b.optString("a"), b.optString("why"))
            }
            return@ToolScaffold
        }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(st.json?.optJSONArray("books").objs(), key = { it.optString("t") + it.optString("a") }) { b ->
                val t = b.optString("t"); val a = b.optString("a")
                val wished = wishes.any { it.id == "ai:" + (t + "|" + a).lowercase() }
                OutlinedCard(Modifier.fillMaxWidth().animateItem()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(b.optString("why"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onFind("$t $a".trim()) }) { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Text(" В каталогах") }
                            OutlinedButton(onClick = { val w = Wishlist.get(ctx); if (wished) w.remove("ai:" + (t + "|" + a).lowercase()) else w.addByName(t, a, b.optString("why")) }) {
                                Icon(if (wished) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, Modifier.size(18.dp)); Text(if (wished) " В списке" else " Хочу прочитать")
                            }
                        }
                    }
                }
            }
            item { Text("Ищем только в легальных бесплатных каталогах: Викитека, Gutenberg и твои OPDS.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

internal fun IntelRulesCap(s: String) = io.github.galis228.materialereader.ai.IntelRules.cap(s)
