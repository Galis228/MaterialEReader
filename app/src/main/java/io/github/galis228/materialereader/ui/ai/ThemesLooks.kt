package io.github.galis228.materialereader.ui.ai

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.ITheme
import io.github.galis228.materialereader.ai.Intel
import kotlin.math.sqrt

/*
 * The looks of «Темы и мотивы» besides the chart: «Тепловая карта» (themes × parts, the brighter the cell the more
 * the theme matters there) and «Пузыри» (the bigger the bubble the more the theme matters up to your place).
 */

private val HEAT = listOf(0xFFE0644B, 0xFF5EA3FF, 0xFFC7A23A, 0xFF5ED3A6, 0xFFC08CFF, 0xFFFF8A65, 0xFF4DB6AC, 0xFFF06292, 0xFF9CCC65, 0xFF7986CB).map { Color(it) }
private val WORDS = listOf("не встречается", "мельком", "заметна", "в центре")

@Composable
fun ThemesLookBody(look: Int, intel: Intel, last: Int, onOpen: (String) -> Unit, motifs: Boolean?) {
    val themes = remember(intel, last, motifs) {
        intel.themes.values.filter { motifs == null || it.motif == motifs }.sortedByDescending { t -> (0..last).sumOf { t.weight[it] ?: 0 } }
    }
    if (themes.isEmpty()) { Text("Тем пока не найдено", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    when (look) {
        1 -> Heat(intel, themes, last, onOpen)
        2 -> Bubbles(intel, themes, last, onOpen)
        else -> Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            themes.take(6).forEachIndexed { i, t ->
                Text(IntelRulesCap(t.name), fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth().height(36.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    (0..last).forEach { u -> Box(Modifier.weight(1f).fillMaxHeight(((t.weight[u] ?: 0) / 3f).coerceAtLeast(.05f)).clip(RoundedCornerShape(3.dp)).background(HEAT[i % HEAT.size])) }
                }
            }
        }
    }
}

@Composable
private fun Heat(intel: Intel, themes: List<ITheme>, last: Int, onOpen: (String) -> Unit) {
    var sel by remember { mutableStateOf<Pair<String, Int>?>(null) }
    val cell = 34
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 8.dp, bottom = 24.dp)) {
        Row(Modifier.padding(start = 12.dp)) {
            // the theme names stay put; the parts scroll sideways
            Column(Modifier.width(120.dp)) {
                Spacer(Modifier.height(28.dp))
                themes.forEachIndexed { i, t ->
                    Box(Modifier.height((cell + 4).dp).fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onOpen(t.name) }, Alignment.CenterStart) {
                        Text(IntelRulesCap(t.name), style = MaterialTheme.typography.labelLarge, color = HEAT[i % HEAT.size], fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(end = 12.dp)) {
                (0..last).forEach { u ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("${u + 1}", Modifier.height(28.dp).padding(top = 4.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        themes.forEachIndexed { i, t ->
                            val v = t.weight[u] ?: 0
                            val top = themes.maxOf { it.weight[u] ?: 0 }.let { it > 0 && it == v }
                            val on = sel == t.name to u
                            Box(Modifier.padding(2.dp).size(cell.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (v == 0) MaterialTheme.colorScheme.surfaceContainerHigh else HEAT[i % HEAT.size].copy(alpha = .25f + .25f * v))
                                .then(if (on) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, RoundedCornerShape(8.dp)) else Modifier)
                                .clickable { sel = if (on) null else t.name to u }, Alignment.Center) {
                                if (top) Text("★", color = Color.White, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }
        sel?.let { (n, u) ->
            val t = intel.themes[n] ?: return@let
            val v = t.weight[u] ?: 0
            Surface(Modifier.fillMaxWidth().padding(16.dp, 12.dp, 16.dp, 0.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(14.dp)) {
                    Text("${IntelRulesCap(n)} в «${intel.units.getOrNull(u)?.title ?: ""}»: ${WORDS[v.coerceIn(0, 3)]}", fontWeight = FontWeight.SemiBold)
                    t.moments.firstOrNull { it.first == u }?.let { Text(IntelRulesCap(it.second), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium) }
                    Text(t.desc, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onOpen(n) }, contentPadding = PaddingValues(0.dp)) { Text("Все места и герои") }
                }
            }
        }
        Text("Строки — темы, столбцы — части книги. Чем ярче клетка, тем важнее тема в части; ★ — главная в части. Тап по клетке — что там.",
            Modifier.padding(16.dp, 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Bubbles(intel: Intel, themes: List<ITheme>, last: Int, onOpen: (String) -> Unit) {
    var sel by remember { mutableStateOf<String?>(null) }
    val list = themes.take(14)
    val sums = list.map { t -> (0..last).sumOf { t.weight[it] ?: 0 }.coerceAtLeast(1) }
    val maxS = sums.maxOrNull() ?: 1
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(8.dp)) {
            val w = maxWidth.value
            // a simple packing: the biggest bubbles first, each one placed where it fits closest to the middle
            val placed = remember(list, w, last) {
                val out = ArrayList<Triple<Float, Float, Float>>()
                list.indices.forEach { i ->
                    val r = (22f + 58f * sqrt(sums[i].toFloat() / maxS))
                    var best: Pair<Float, Float>? = null; var bestD = Float.MAX_VALUE
                    var y = r
                    while (y < 1400f && best == null || y < (best?.second ?: 0f) + 60f) {
                        var x = r
                        while (x <= w - r) {
                            if (out.none { (ox, oy, or) -> val dx = ox - x; val dy = oy - y; dx * dx + dy * dy < (or + r + 4) * (or + r + 4) }) {
                                val d = (x - w / 2) * (x - w / 2) + y * y * .6f
                                if (d < bestD) { bestD = d; best = x to y }
                            }
                            x += 8f
                        }
                        y += 8f
                        if (y > 2000f) break
                    }
                    val (bx, by) = best ?: (w / 2 to (out.maxOfOrNull { it.second + it.third } ?: 0f) + r)
                    out.add(Triple(bx, by, r))
                }
                out
            }
            Box(Modifier.fillMaxWidth().height(((placed.maxOfOrNull { it.second + it.third } ?: 100f) + 8f).dp)) {
                list.forEachIndexed { i, t ->
                    val (x, y, r) = placed[i]
                    val c = HEAT[i % HEAT.size]
                    val on = sel == t.name
                    Box(Modifier.offset((x - r).dp, (y - r).dp).size((2 * r).dp).clip(CircleShape).background(c.copy(alpha = if (on) .95f else .8f))
                        .then(if (on) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .clickable { sel = if (on) null else t.name }, Alignment.Center) {
                        Text(IntelRulesCap(t.name), Modifier.padding(6.dp), color = Color.White, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold,
                            fontSize = (10 + r / 9).coerceAtMost(17f).sp, maxLines = 3, overflow = TextOverflow.Ellipsis, lineHeight = (12 + r / 9).coerceAtMost(19f).sp)
                    }
                }
            }
        }
        sel?.let { n -> intel.themes[n] }?.let { t ->
            val w = (0..last).map { t.weight[it] ?: 0 }
            val best = w.indices.maxByOrNull { w[it] } ?: 0
            Surface(Modifier.fillMaxWidth().padding(16.dp, 4.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(14.dp)) {
                    Text(IntelRulesCap(t.name), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text(t.desc, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                    Text("Сильнее всего в «${intel.units.getOrNull(best)?.title ?: ""}». Есть в ${w.count { it > 0 }} из ${last + 1} частей.", Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { onOpen(t.name) }, contentPadding = PaddingValues(0.dp)) { Text("Все места и герои") }
                }
            }
        }
        Text("Размер пузыря — насколько тема важна до твоего места. Тап — подробнее.", Modifier.padding(16.dp, 8.dp, 16.dp, 24.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
