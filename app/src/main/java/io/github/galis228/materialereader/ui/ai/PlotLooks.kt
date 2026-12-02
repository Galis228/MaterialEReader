package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Intel
import org.json.JSONObject

/*
 * «Сюжет одним экраном» as «Комикс» (a strip of panels, one per part) and «Дорога героя» (the hero's road with
 * a milestone per part) — both drawn from the recaps, no extra request to the AI.
 * «Похожие книги» as «Полка» (spines on a shelf) and «Почему похоже» (what it shares with your book, and how much).
 */

@Composable
fun PlotLookBody(look: Int, intel: Intel, onOpenAt: (Int) -> Unit) {
    val parts = remember(intel) { intel.recaps.values.sortedBy { it.unit } }
    if (parts.isEmpty()) { Text("Сюжет соберётся из пересказов, когда ИИ прочитает книгу до твоего места.", Modifier.padding(16.dp)); return }
    if (look == 1) Comic(intel, parts, onOpenAt) else Road(intel, parts, onOpenAt)
}

@Composable
private fun Comic(intel: Intel, parts: List<io.github.galis228.materialereader.ai.IRecap>, onOpenAt: (Int) -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val paper = MaterialTheme.colorScheme.surfaceContainerLowest
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp, 8.dp, 12.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        (parts.map { it as Any } + "end").chunked(2).forEach { row ->
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { x ->
                    Box(Modifier.weight(1f).fillMaxHeight().border(3.dp, ink, RoundedCornerShape(4.dp)).clip(RoundedCornerShape(4.dp)).background(paper)
                        .then(if (x is io.github.galis228.materialereader.ai.IRecap) Modifier.clickable { intel.units.getOrNull(x.unit)?.let { onOpenAt(it.start) } } else Modifier)) {
                        if (x is io.github.galis228.materialereader.ai.IRecap) Column(Modifier.padding(bottom = 10.dp)) {
                            Surface(color = Color(0xFFFFE082), contentColor = Color(0xFF2B2B2B), border = BorderStroke(2.dp, ink)) {
                                Text("ЧАСТЬ ${x.unit + 1}. " + (intel.units.getOrNull(x.unit)?.title ?: "").uppercase(), Modifier.fillMaxWidth().padding(6.dp, 3.dp),
                                    fontSize = 10.sp, fontWeight = FontWeight.Black, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            // the speech balloon
                            Surface(Modifier.padding(8.dp, 10.dp, 8.dp, 6.dp), shape = RoundedCornerShape(18.dp), color = Color.White, contentColor = Color(0xFF1B1B1B), border = BorderStroke(2.dp, ink)) {
                                Text(x.line, Modifier.padding(10.dp, 8.dp), fontSize = 13.sp, fontWeight = FontWeight.Medium, lineHeight = 16.sp)
                            }
                            Row(Modifier.padding(start = 10.dp), horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                                x.who.take(4).forEach { n -> Box(Modifier.border(2.dp, ink, CircleShape)) { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 34) } }
                            }
                        } else Box(Modifier.fillMaxSize().defaultMinSize(minHeight = 120.dp), Alignment.Center) {
                            Text("Продолжение\nследует…", textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontStyle = FontStyle.Italic, fontSize = 18.sp, modifier = Modifier.rotate(-6f))
                        }
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Road(intel: Intel, parts: List<io.github.galis228.materialereader.ai.IRecap>, onOpenAt: (Int) -> Unit) {
    val road = MaterialTheme.colorScheme.surfaceContainerHighest
    val mark = MaterialTheme.colorScheme.onSurfaceVariant
    val pri = MaterialTheme.colorScheme.primary
    val step = 150
    val hero = mainHero(intel, parts.last().unit)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BoxWithConstraints(Modifier.fillMaxWidth().height((60 + parts.size * step + 90).dp)) {
            val w = maxWidth.value
            fun x(i: Int) = if (i % 2 == 0) w * .28f else w * .72f
            Canvas(Modifier.matchParentSize()) {
                val p = Path().apply {
                    moveTo(w / 2 * density, 0f)
                    parts.indices.forEach { i ->
                        val y0 = (40 + i * step).dp.toPx(); val y1 = (40 + (i + 1) * step).dp.toPx()
                        quadraticTo(x(i).dp.toPx(), y0, x(i).dp.toPx(), (y0 + y1) / 2 - step / 4f * density)
                    }
                    lineTo(w / 2 * density, (60 + parts.size * step + 40).dp.toPx())
                }
                drawPath(p, road, style = Stroke(26.dp.toPx(), cap = StrokeCap.Round))
                drawPath(p, mark, style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f))))
            }
            parts.forEachIndexed { i, r ->
                val cx = x(i); val cy = (40 + i * step) + step / 2 - step / 4
                Box(Modifier.offset((cx - 18).dp, (cy - 18).dp).size(36.dp).clip(CircleShape).background(pri), Alignment.Center) {
                    Text("${r.unit + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
                val left = i % 2 == 1
                Surface(onClick = { intel.units.getOrNull(r.unit)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.offset((if (left) 10f else cx + 26f).dp, (cy - 34).dp).width((if (left) cx - 46f else w - cx - 36f).coerceAtLeast(120f).dp)) {
                    Column(Modifier.padding(10.dp)) {
                        Text(intel.units.getOrNull(r.unit)?.title ?: "", style = MaterialTheme.typography.labelMedium, color = pri, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(r.line, style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            // where the reader is: the flag at the end of the road so far
            Column(Modifier.offset((w / 2 - 70).dp, (40 + parts.size * step).dp).width(140.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Icons.Rounded.Flag, null, Modifier.size(34.dp), tint = Color(0xFFE8710A))
                Text("Ты здесь", fontWeight = FontWeight.Bold)
                hero?.let { Text("путь: ${it.name.substringBefore(' ')}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
    }
}

@Composable
fun SimilarLookBody(look: Int, books: List<JSONObject>, wished: (JSONObject) -> Boolean, onFind: (JSONObject) -> Unit, onWish: (JSONObject) -> Unit) {
    if (books.isEmpty()) return
    if (look == 1) Shelf(books, wished, onFind, onWish) else Why(books, wished, onFind, onWish)
}

private fun spine(s: String) = listOf(0xFF6D4C41, 0xFF1F4E79, 0xFF8E2430, 0xFFA1742A, 0xFF2E3B4E, 0xFF3E6B48, 0xFF5B3A7A, 0xFF7A4A2A).let { Color(it[Math.floorMod(s.hashCode(), it.size)]) }

@Composable
private fun Shelf(books: List<JSONObject>, wished: (JSONObject) -> Boolean, onFind: (JSONObject) -> Unit, onWish: (JSONObject) -> Unit) {
    var sel by remember { mutableStateOf<JSONObject?>(null) }
    val wood = Color(0xFF8D6E63)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).height(270.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            books.forEachIndexed { i, b ->
                val t = b.optString("t"); val on = sel === b
                Box(Modifier.width((48 + i % 3 * 8).dp).fillMaxHeight(.72f + .07f * (i % 4)).offset(y = if (on) (-14).dp else 0.dp)
                    .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)).background(spine(t)).clickable { sel = if (on) null else b }, Alignment.Center) {
                    Text(t, Modifier.rotate(-90f).requiredWidth(220.dp), color = Color.White, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 13.sp,
                        textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (wished(b)) Icon(Icons.Rounded.Bookmark, null, Modifier.align(Alignment.TopCenter).size(16.dp), tint = Color(0xFFFFD54F))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(3.dp)).background(wood))
        Text("Тап по корешку — подробнее", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        sel?.let { b ->
            Surface(Modifier.fillMaxWidth().padding(top = 12.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(16.dp)) {
                    Text(b.optString("t"), style = MaterialTheme.typography.titleLarge, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
                    Text(b.optString("a"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(b.optString("why"), Modifier.padding(top = 8.dp))
                    BookButtons(b, wished(b), onFind, onWish)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Why(books: List<JSONObject>, wished: (JSONObject) -> Boolean, onFind: (JSONObject) -> Unit, onWish: (JSONObject) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        books.sortedByDescending { it.optInt("match", 0) }.forEach { b ->
            val m = b.optInt("match", -1)
            val pri = MaterialTheme.colorScheme.primary
            val track = MaterialTheme.colorScheme.surfaceContainerHighest
            Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(62.dp), Alignment.Center) {
                            Canvas(Modifier.matchParentSize()) {
                                drawArc(track, 0f, 360f, false, style = Stroke(7.dp.toPx()))
                                if (m >= 0) drawArc(pri, -90f, 3.6f * m.coerceIn(0, 100), false, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                            }
                            Text(if (m >= 0) "$m%" else "—", fontWeight = FontWeight.Bold)
                        }
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(b.optString("t"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            Text(b.optString("a"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    val share = b.optJSONArray("share")?.let { a -> (0 until a.length()).map { a.optString(it) } }.orEmpty().filter { it.isNotBlank() }
                    if (share.isNotEmpty()) {
                        Text("ОБЩЕЕ С ТВОЕЙ КНИГОЙ", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            share.forEach { s -> Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.secondaryContainer) { Text(s, Modifier.padding(8.dp, 4.dp), style = MaterialTheme.typography.labelMedium) } }
                        }
                    }
                    Text(b.optString("why"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                    BookButtons(b, wished(b), onFind, onWish)
                }
            }
        }
        if (books.none { it.has("match") }) Text("Процент сходства появится, когда подборка обновится (кнопка ↻ вверху).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BookButtons(b: JSONObject, wished: Boolean, onFind: (JSONObject) -> Unit, onWish: (JSONObject) -> Unit) {
    Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onFind(b) }) { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Text(" В каталогах") }
        OutlinedButton(onClick = { onWish(b) }) { Icon(if (wished) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, Modifier.size(18.dp)); Text(if (wished) " В списке" else " Хочу прочитать") }
    }
}
