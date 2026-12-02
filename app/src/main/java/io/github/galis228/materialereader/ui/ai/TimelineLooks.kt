package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.IEvent
import io.github.galis228.materialereader.ai.Intel

/*
 * The looks of «Хронология» besides «Лента»: «Шкала» (a horizontal line through the parts, events as dots
 * above and below it) and «Метро» (each hero a coloured line, their events stations on it).
 */

@Composable
fun TimelineLookBody(look: Int, intel: Intel, list: List<IEvent>, onOpen: (IEvent) -> Unit) {
    if (list.isEmpty()) { Text("Под фильтры ничего не подходит", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    if (look == 2) Metro(intel, list, onOpen) else Scale(intel, list, onOpen)
}

@Composable
private fun Scale(intel: Intel, list: List<IEvent>, onOpen: (IEvent) -> Unit) {
    val units = list.map { it.unit }.distinct().sorted()
    val partW = 210
    val axis = 190
    val outline = MaterialTheme.colorScheme.outline
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Box(Modifier.width((units.size * partW + 40).dp).fillMaxHeight()) {
                Canvas(Modifier.matchParentSize()) {
                    val y = axis.dp.toPx()
                    drawLine(outline, Offset(16.dp.toPx(), y), Offset(size.width - 16.dp.toPx(), y), 4.dp.toPx(), StrokeCap.Round)
                    units.indices.forEach { i ->
                        val x = (20 + i * partW).dp.toPx()
                        drawLine(outline, Offset(x, y - 10.dp.toPx()), Offset(x, y + 10.dp.toPx()), 2.dp.toPx())
                    }
                }
                units.forEachIndexed { i, u ->
                    Text(intel.units.getOrNull(u)?.title ?: "", Modifier.offset((24 + i * partW).dp, (axis + 16).dp).width((partW - 20).dp),
                        style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    val evs = list.filter { it.unit == u }
                    evs.forEachIndexed { j, e ->
                        val up = j % 2 == 0
                        val level = j / 2
                        val x = 34 + i * partW + (level % 3) * 52
                        val k = EVENT_KINDS[e.type] ?: EVENT_KINDS["turn"]!!
                        val d = 12 + e.imp * 4
                        val cy = if (up) axis - 36 - (level % 4) * 38 else axis + 46 + (level % 4) * 38
                        // the stem from the line to the dot
                        Box(Modifier.offset((x + d / 2 - 1).dp, (if (up) cy + d / 2 else axis).dp).width(2.dp).height((if (up) axis - cy - d / 2 else cy - axis + d / 2).coerceAtLeast(0).dp).background(k.second.copy(alpha = .6f)))
                        Row(Modifier.offset(x.dp, cy.dp).widthIn(max = 150.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpen(e) }, verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(d.dp).clip(CircleShape).background(k.second))
                            Text(e.title, Modifier.padding(start = 6.dp, end = 4.dp), style = MaterialTheme.typography.labelMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (e.imp >= 3) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
        }
        Text("Листай вбок. Размер точки — важность события, цвет — его вид. Тап — подробности.", Modifier.padding(16.dp, 4.dp, 16.dp, 12.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Metro(intel: Intel, list: List<IEvent>, onOpen: (IEvent) -> Unit) {
    val heroes = remember(list) {
        list.flatMap { it.people }.filter { intel.people[it]?.minor != true }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(7).map { it.key }
    }
    val evs = list.filter { e -> e.people.any { it in heroes } }
    if (heroes.isEmpty() || evs.isEmpty()) { Text("У событий пока нет героев", Modifier.padding(16.dp)); return }
    val colW = 58; val laneH = 62; val left = 92; val top = 40
    val surface = MaterialTheme.colorScheme.surface
    val bounds = evs.mapIndexed { i, e -> e.unit to i }.groupBy({ it.first }, { it.second })
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            val w = left + evs.size * colW + 40
            Box(Modifier.width(w.dp).height((top + heroes.size * laneH + 20).dp)) {
                val colors = heroes.map { groupColor(intel.people[it]?.group ?: "") }
                Canvas(Modifier.matchParentSize()) {
                    // parts: light stripes behind the columns
                    bounds.entries.forEachIndexed { k, (_, idx) ->
                        if (k % 2 == 1) drawRect(Color.Gray.copy(alpha = .07f), Offset((left + idx.first() * colW).dp.toPx(), 0f),
                            androidx.compose.ui.geometry.Size(((idx.last() - idx.first() + 1) * colW).dp.toPx(), size.height))
                    }
                    heroes.forEachIndexed { j, h ->
                        val y = (top + j * laneH + laneH / 2).dp.toPx()
                        val mine = evs.indices.filter { h in evs[it].people }
                        if (mine.isEmpty()) return@forEachIndexed
                        val x0 = (left + mine.first() * colW + colW / 2).dp.toPx(); val x1 = (left + mine.last() * colW + colW / 2).dp.toPx()
                        drawLine(colors[j], Offset(x0, y), Offset(maxOf(x1, x0 + 1f), y), 8.dp.toPx(), StrokeCap.Round)
                    }
                    // an event shared by several heroes: one interchange joining their lines
                    evs.forEachIndexed { i, e ->
                        val on = heroes.indices.filter { heroes[it] in e.people }
                        if (on.size > 1) {
                            val x = (left + i * colW + colW / 2).dp.toPx()
                            drawLine(Color.Gray.copy(alpha = .6f), Offset(x, (top + on.first() * laneH + laneH / 2).dp.toPx()), Offset(x, (top + on.last() * laneH + laneH / 2).dp.toPx()), 6.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
                // part names over their stretch
                bounds.entries.forEach { (u, idx) ->
                    Text(intel.units.getOrNull(u)?.title ?: "", Modifier.offset((left + idx.first() * colW + 4).dp, 8.dp).width(((idx.last() - idx.first() + 1) * colW - 8).coerceAtLeast(50).dp),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                heroes.forEachIndexed { j, h ->
                    Text(h.substringBefore(' '), Modifier.offset(8.dp, (top + j * laneH + laneH / 2 - 9).dp).width((left - 12).dp), color = colors.getOrElse(j) { Color.Gray },
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    evs.forEachIndexed { i, e ->
                        if (h !in e.people) return@forEachIndexed
                        val s = if (e.imp >= 3) 22 else 18
                        Box(Modifier.offset((left + i * colW + colW / 2 - s / 2).dp, (top + j * laneH + laneH / 2 - s / 2).dp).size(s.dp).clip(CircleShape)
                            .background(surface).border(5.dp, colors[j], CircleShape).clickable { onOpen(e) })
                    }
                }
            }
        }
        Text("У каждого героя своя линия, события — станции. Станция на нескольких линиях — общее событие. Тап — подробности.", Modifier.padding(16.dp, 8.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

