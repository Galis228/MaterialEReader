@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import kotlinx.coroutines.launch
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.IRecap
import io.github.galis228.materialereader.ai.Intel

/** Recaps of what's been read: since last time, the last part, the whole book so far, or chosen parts. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecapScreen(bookId: String, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val ctx = LocalContext.current
    val bc = rememberBookCtx(bookId)
    val prefs = remember { ctx.getSharedPreferences("ai_seen", 0) }
    val lastSeen = remember(bookId) { prefs.getInt("recap_$bookId", -1) }
    var scope by rememberSaveable { mutableStateOf(if (lastSeen >= 0) "since" else "last") }
    var length by rememberSaveable { mutableIntStateOf(1) }
    var simple by rememberSaveable { mutableStateOf(false) }
    var picked by rememberSaveable { mutableStateOf(setOf<Int>()) }
    var quiz by rememberSaveable { mutableStateOf(false) }
    val look = rememberLook("recap")
    ToolScaffold("Пересказы", bc?.let { "«${it.entry.title}»" } ?: "", "tool-recap", onBack, actions = {
        LookButton("recap", bookId)
        IconButton(onClick = { bc?.let { shareConspect(ctx, it.entry.title, it.intel) } }) { Icon(Icons.Rounded.IosShare, "Конспект") }
    }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.recaps.isEmpty()) { IntelEmpty(bookId, "Пересказы появятся, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
        DisposableEffect(bookId) { onDispose { prefs.edit().putInt("recap_$bookId", last).apply() } }
        IntelProgressBar(bookId)
        LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val scopes = buildList {
                if (lastSeen in 0 until last) add("since" to "С прошлого раза")
                add("last" to "Последняя часть"); add("all" to "Вся книга до места"); add("pick" to "Выбрать части")
            }
            items(scopes) { (k, l) -> FilterChip(scope == k, { scope = k }, label = { Text(l) }) }
        }
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                listOf("Строка", "Абзац", "Подробно").forEachIndexed { i, l -> SegmentedButton(length == i, { length = i }, SegmentedButtonDefaults.itemShape(i, 3)) { Text(l) } }
            }
            Spacer(Modifier.width(8.dp))
            FilterChip(simple, { simple = !simple }, label = { Text("Проще") })
        }
        val units = when (scope) {
            "since" -> (lastSeen + 1..last).toList()
            "last" -> listOf(last)
            "pick" -> picked.sorted()
            else -> (0..last).toList()
        }.filter { intel.recaps[it] != null }
        if (look > 0 && scope != "pick") { Box(Modifier.weight(1f)) { RecapLookBody(look, intel, units, length, simple, onOpenAt, onOpenTool) }; return@ToolScaffold }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (scope == "pick") item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    (0..last).filter { intel.recaps[it] != null }.forEach { u ->
                        FilterChip(u in picked, { picked = if (u in picked) picked - u else picked + u }, label = { Text(intel.units[u].title.take(22)) })
                    }
                }
            }
            if (scope == "all" && intel.past.isNotEmpty()) item(key = "past") {
                // the earlier volumes of the series, a line per part
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Прошлые тома серии", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        intel.past.forEach { v ->
                            Text(v.title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                            v.recaps.forEach { (_, line) -> Text("• $line", style = MaterialTheme.typography.bodyMedium) }
                        }
                    }
                }
            }
            if (scope == "all" && length == 0 && units.size > 3) item {
                // the whole book in one breath: one line per part
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Вся книга до твоего места", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(units.joinToString(" ") { u -> intel.recaps[u]!!.let { if (simple && it.kid.isNotBlank()) it.kid else it.line } }, Modifier.padding(top = 6.dp))
                    }
                }
            } else items(units, key = { it }) { u -> RecapCard(intel, intel.recaps[u]!!, length, simple, Modifier.animateItem(), onOpenAt, onOpenTool) }
            if (units.isEmpty()) item { Text(if (scope == "pick") "Отметь части выше." else "Здесь пока пусто.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            val qs = units.mapNotNull { u -> intel.recaps[u]?.quiz?.let { u to it } }
            if (qs.isNotEmpty()) item {
                OutlinedButton(onClick = { quiz = !quiz }, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.Quiz, null); Text(if (quiz) "  Скрыть проверку" else "  Проверь себя · ${qs.size} вопр.") }
            }
            if (quiz) items(qs, key = { "q" + it.first }) { (u, z) -> QuizCard(u, z.q, z.options, z.right, intel, onOpenAt) }
        }
    }
}

/** The recaps in a look: «Главы» (cards), «Карусель» (one part per page) or «Конспект» (a notebook). */
@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun RecapLookBody(look: Int, intel: Intel, units: List<Int>, length: Int, simple: Boolean, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    if (units.isEmpty()) { Text("Здесь пока пусто.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    fun main(r: IRecap) = when { simple && r.kid.isNotBlank() -> r.kid; length == 0 -> r.line; else -> r.details.ifBlank { r.line } }
    when (look) {
        1 -> {
            val pager = androidx.compose.foundation.pager.rememberPagerState(units.size - 1) { units.size }
            val scope = rememberCoroutineScope()
            Column(Modifier.fillMaxSize()) {
                androidx.compose.foundation.pager.HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp) { i ->
                    val r = intel.recaps[units[i]] ?: return@HorizontalPager
                    Surface(Modifier.fillMaxSize().padding(vertical = 8.dp), shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()).padding(22.dp)) {
                            Text("ЧАСТЬ ${units[i] + 1}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, letterSpacing = androidx.compose.ui.unit.TextUnit(2f, androidx.compose.ui.unit.TextUnitType.Sp))
                            Text(intel.units.getOrNull(r.unit)?.title ?: "", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                            Text(r.line, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                            if (length > 0 || simple) Text(main(r), Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
                            if (r.who.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.who.forEach { n -> AssistChip(onClick = { onOpenTool("map", n) }, label = { Text(n.substringBefore(' ')) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) }
                            }
                            r.changes.forEach { Text("• $it", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium) }
                            if (r.open.isNotBlank()) Surface(Modifier.padding(top = 12.dp), shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Text("? " + r.open, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
                            }
                            TextButton(onClick = { intel.units.getOrNull(r.unit)?.let { onOpenAt(it.start) } }, Modifier.padding(top = 6.dp)) { Text("К месту в книге") }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(8.dp, 4.dp, 8.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } }, enabled = pager.currentPage > 0) { Icon(Icons.Rounded.ChevronLeft, "Раньше") }
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
                        units.indices.toList().takeLast(14).forEach { i -> Box(Modifier.padding(3.dp).size(if (i == pager.currentPage) 10.dp else 7.dp)
                            .clip(androidx.compose.foundation.shape.CircleShape).background(if (i == pager.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) }
                    }
                    IconButton(onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } }, enabled = pager.currentPage < units.size - 1) { Icon(Icons.Rounded.ChevronRight, "Дальше") }
                }
            }
        }
        2 -> {
            // a notebook: a red margin, ruled paper, markers for who, what changed and the open question
            val dark = MaterialTheme.colorScheme.surface.let { (it.red + it.green + it.blue) / 3f < .5f }
            val paper = if (dark) Color(0xFF1F1E22) else Color(0xFFFDFBF4)
            val ink = if (dark) Color(0xFFDAD5CB) else Color(0xFF26323F)
            val rule = if (dark) Color(0xFF2F3A46) else Color(0xFFD6E3F0)
            val margin = Color(0xFFE57373)
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp)) {
                item {
                    Surface(shape = RoundedCornerShape(8.dp), color = paper, contentColor = ink, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Box(Modifier.drawBehind {
                            var y = 28.dp.toPx(); while (y < size.height) { drawLine(rule, androidx.compose.ui.geometry.Offset(0f, y), androidx.compose.ui.geometry.Offset(size.width, y), 1.dp.toPx()); y += 26.dp.toPx() }
                            drawLine(margin, androidx.compose.ui.geometry.Offset(34.dp.toPx(), 0f), androidx.compose.ui.geometry.Offset(34.dp.toPx(), size.height), 1.5.dp.toPx())
                        }) {
                            Column(Modifier.padding(start = 46.dp, end = 14.dp, top = 14.dp, bottom = 18.dp)) {
                                units.forEach { u ->
                                    val r = intel.recaps[u] ?: return@forEach
                                    Text(intel.units.getOrNull(u)?.title ?: "", Modifier.padding(top = 10.dp).clickable { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } },
                                        fontFamily = androidx.compose.ui.text.font.FontFamily.Serif, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text(main(r), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
                                    if (r.who.isNotEmpty()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                                        Marker("КТО", Color(0xFF5C6BC0))
                                        Text(r.who.joinToString(", ") { it.substringBefore(' ') }, Modifier.padding(start = 6.dp).clickable { onOpenTool("map", r.who.first()) }, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    if (r.changes.isNotEmpty()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                                        Marker("ИЗМЕН.", Color(0xFF43A047))
                                        Column(Modifier.padding(start = 6.dp)) { r.changes.forEach { Text(it, Modifier.background(Color(0x55FFEB3B)), style = MaterialTheme.typography.bodyMedium) } }
                                    }
                                    if (r.open.isNotBlank()) Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                                        Marker("?", margin)
                                        Text(r.open, Modifier.padding(start = 6.dp), color = margin, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        else -> Column(Modifier.fillMaxSize().padding(16.dp, 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            units.takeLast(4).forEach { u -> intel.recaps[u]?.let { RecapCard(intel, it, length, simple, Modifier, onOpenAt, onOpenTool) } }
        }
    }
}

@Composable
private fun Marker(t: String, c: Color) = Surface(shape = RoundedCornerShape(6.dp), color = c) {
    Text(t, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), color = Color.White, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecapCard(intel: Intel, r: IRecap, length: Int, simple: Boolean, modifier: Modifier, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val unit = intel.units.getOrNull(r.unit)
    OutlinedCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp).animateContentSize()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(unit?.title ?: "", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                IconButton(onClick = { unit?.let { onOpenAt(it.start) } }) { Icon(Icons.AutoMirrored.Rounded.MenuBook, "К месту в книге") }
            }
            AnimatedContent(Triple(length, simple, r.updatedAt), transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "recap") { (len, kid, _) ->
                Column {
                    val main = when {
                        kid && r.kid.isNotBlank() -> r.kid
                        len == 0 -> r.line
                        else -> r.details.ifBlank { r.line }
                    }
                    Text(main, style = if (len == 0) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.bodyMedium)
                    if (len == 2) {
                        if (r.who.isNotEmpty()) {
                            Text("Кто действует", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                r.who.forEach { n -> AssistChip(onClick = { onOpenTool("map", n) }, label = { Text(n) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) }
                            }
                        }
                        if (r.changes.isNotEmpty()) {
                            Text("Что изменилось", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
                            r.changes.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                        }
                        if (r.open.isNotBlank()) Surface(Modifier.padding(top = 10.dp), shape = RoundedCornerShape(12.dp), color = Color(0xFFFFF1E6)) {
                            Text("Открытый вопрос: " + r.open, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                        if (r.quote.isNotBlank()) Surface(Modifier.padding(top = 10.dp), shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                            Text("«${r.quote.trim('«', '»', '"')}»", Modifier.padding(10.dp), fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
    }
}



@Composable
private fun QuizCard(u: Int, q: String, options: List<String>, right: Int, intel: Intel, onOpenAt: (Int) -> Unit) {
    // the model always puts the right answer first; shuffle once per question, stably
    val order = remember(u, q) { options.indices.shuffled(java.util.Random(q.hashCode().toLong())) }
    var chosen by rememberSaveable(u, q) { mutableIntStateOf(-1) }
    Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(q, fontWeight = FontWeight.SemiBold)
            order.forEach { i ->
                val ok = i == right
                val col = when { chosen < 0 -> MaterialTheme.colorScheme.outline; ok -> Color(0xFF2E7D32); i == chosen -> MaterialTheme.colorScheme.error; else -> MaterialTheme.colorScheme.outlineVariant }
                OutlinedButton(onClick = { if (chosen < 0) chosen = i }, Modifier.fillMaxWidth(), border = BorderStroke(if (chosen >= 0 && (ok || i == chosen)) 2.dp else 1.dp, col)) {
                    Text(options[i], Modifier.weight(1f))
                    if (chosen >= 0 && ok) Icon(Icons.Rounded.Check, null, tint = col)
                }
            }
            if (chosen >= 0 && chosen != right) TextButton(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }) { Text("Перечитать это место") }
        }
    }
}

private fun shareConspect(ctx: android.content.Context, title: String, intel: Intel) {
    val text = buildString {
        append("Конспект «$title»\n")
        intel.recaps.values.sortedBy { it.unit }.forEach { r ->
            append("\n").append(intel.units.getOrNull(r.unit)?.title ?: "").append("\n").append(r.details.ifBlank { r.line }).append("\n")
            if (r.changes.isNotEmpty()) append(r.changes.joinToString("\n") { "• $it" }).append("\n")
        }
    }
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Конспект"))
}
