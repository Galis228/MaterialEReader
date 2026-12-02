package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.Intel

/*
 * The looks of «Карта мест» besides the illustrated map: «Путеводитель» (the places in the order the book visits them)
 * and «Схема» (a metro map: places are stations, each part of the book is a line through the places it visits).
 */

private val LINE_COLORS = listOf(0xFFE53935, 0xFF1E88E5, 0xFF43A047, 0xFFFB8C00, 0xFF8E24AA, 0xFF00ACC1, 0xFFD81B60, 0xFF6D4C41, 0xFF3949AB, 0xFF7CB342).map { Color(it) }

@Composable
fun PlacesLookBody(look: Int, intel: Intel, hero: String?, onOpen: (String) -> Unit) {
    val places = remember(intel) { intel.places.values.sortedBy { it.units.minOrNull() ?: 0 } }
    val shown = if (hero == null) places else places.filter { hero in it.people }
    if (shown.isEmpty()) { Text("Мест пока нет", Modifier.padding(16.dp)); return }
    if (look == 2) Scheme(intel, shown, onOpen) else Guide(intel, shown, places, onOpen)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Guide(intel: Intel, shown: List<io.github.galis228.materialereader.ai.IPlace>, all: List<io.github.galis228.materialereader.ai.IPlace>, onOpen: (String) -> Unit) {
    val line = MaterialTheme.colorScheme.outlineVariant
    LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
        itemsIndexed(shown, key = { _, p -> p.name }) { k, p ->
            val n = all.indexOf(p) + 1
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                // the route: a number in a circle and the line on to the next stop
                Box(Modifier.width(44.dp).fillMaxHeight(), Alignment.TopCenter) {
                    if (k < shown.size - 1) Box(Modifier.padding(top = 20.dp).width(3.dp).fillMaxHeight().background(line))
                    Box(Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                        Text("$n", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(onClick = { onOpen(p.name) }, shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.weight(1f).padding(start = 8.dp, bottom = 12.dp)) {
                    Column(Modifier.padding(14.dp)) {
                        Text(IntelRulesCap(p.name), style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                        if (p.about.isNotBlank()) Text(p.about, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            p.units.sorted().take(4).forEach { u ->
                                Surface(shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                                    Text(intel.units.getOrNull(u)?.title ?: "Часть ${u + 1}", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            if (p.units.size > 4) Text("+${p.units.size - 4}", style = MaterialTheme.typography.labelSmall)
                        }
                        if (p.people.isNotEmpty()) Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            p.people.take(6).forEach { h -> Box(Modifier.padding(end = 3.dp)) { Avatar(h, groupColor(intel.people[h]?.group ?: ""), 24) } }
                            Text("  " + p.people.take(3).joinToString(", ") { it.substringBefore(' ') }, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Scheme(intel: Intel, places: List<io.github.galis228.materialereader.ai.IPlace>, onOpen: (String) -> Unit) {
    val units = remember(places) { places.flatMap { it.units }.distinct().sorted() }
    val cols = 3; val rowH = 120; val top = 30
    val rows = (places.size + cols - 1) / cols
    val surface = MaterialTheme.colorScheme.surface
    val onSurface = MaterialTheme.colorScheme.onSurface
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BoxWithConstraints(Modifier.fillMaxWidth().height((top + rows * rowH + 20).dp).padding(horizontal = 8.dp)) {
            val w = maxWidth.value
            fun at(i: Int): Pair<Float, Float> { val r = i / cols; val c = if (r % 2 == 0) i % cols else cols - 1 - i % cols; return (w * (.18f + .32f * c)) to (top + r * rowH + 24f) }
            Canvas(Modifier.matchParentSize()) {
                units.forEachIndexed { li, u ->
                    val stops = places.indices.filter { u in places[it].units }
                    if (stops.size < 2) return@forEachIndexed
                    val off = (li % 5 - 2) * 3.dp.toPx()
                    val path = Path()
                    stops.forEachIndexed { k, i -> val (x, y) = at(i); val o = Offset(x.dp.toPx() + off, y.dp.toPx() + off); if (k == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
                    drawPath(path, LINE_COLORS[li % LINE_COLORS.size], style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            places.forEachIndexed { i, p ->
                val (x, y) = at(i)
                val big = p.units.size >= 3
                val s = if (big) 24 else 18
                Box(Modifier.offset((x - s / 2).dp, (y - s / 2).dp).size(s.dp).clip(CircleShape).background(surface).border(if (big) 5.dp else 4.dp, onSurface, CircleShape).clickable { onOpen(p.name) })
                Text(IntelRulesCap(p.name), Modifier.offset((x - 60).dp, (y + s / 2 + 2).dp).width(120.dp).clickable { onOpen(p.name) }, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelMedium, fontWeight = if (big) FontWeight.Bold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("ЛИНИИ — ЧАСТИ КНИГИ", Modifier.padding(16.dp, 8.dp, 16.dp, 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        units.forEachIndexed { li, u ->
            Row(Modifier.padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(26.dp).height(6.dp).clip(RoundedCornerShape(3.dp)).background(LINE_COLORS[li % LINE_COLORS.size]))
                Text("  " + (intel.units.getOrNull(u)?.title ?: "Часть ${u + 1}"), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Text("Крупная станция — место, куда книга возвращается чаще. Тап — подробнее.", Modifier.padding(16.dp, 8.dp, 16.dp, 16.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The illustrated map, drawn small for the look previews. */
@Composable
internal fun PlacesPreviewMap(intel: Intel) {
    val places = remember(intel) { intel.places.values.sortedBy { it.units.minOrNull() ?: 0 }.take(12) }
    Box(Modifier.fillMaxSize().padding(12.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFF1E6CC))) {
        Canvas(Modifier.fillMaxSize()) {
            val pts = places.indices.map { i -> val r = i / 3; val c = if (r % 2 == 0) i % 3 else 2 - i % 3; Offset(size.width * (.2f + .3f * c), 60.dp.toPx() + r * 110.dp.toPx()) }
            pts.zipWithNext().forEach { (a, b) -> drawLine(Color(0xFFD8C7A2), a, b, 6.dp.toPx(), StrokeCap.Round) }
            pts.forEach { o -> drawCircle(Color(0xFFB3401F), 12.dp.toPx(), o + Offset(0f, -14.dp.toPx())); drawCircle(Color.White, 4.dp.toPx(), o + Offset(0f, -14.dp.toPx())) }
        }
    }
}
