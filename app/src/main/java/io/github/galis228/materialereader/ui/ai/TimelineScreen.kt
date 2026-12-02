@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.IEvent
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRepo
import kotlinx.coroutines.launch

internal val EVENT_KINDS = linkedMapOf(
    "meet" to Triple("Встреча", Color(0xFF00796B), Icons.Rounded.Groups),
    "love" to Triple("Любовь", Color(0xFFC2185B), Icons.Rounded.Favorite),
    "family" to Triple("Семья", Color(0xFF5F6B7A), Icons.Rounded.Home),
    "battle" to Triple("Битва", Color(0xFF8D5A00), Icons.Rounded.Shield),
    "death" to Triple("Смерть, ранение", Color(0xFF37474F), Icons.Rounded.HeartBroken),
    "conflict" to Triple("Ссора, дуэль", Color(0xFFC62828), Icons.Rounded.Bolt),
    "turn" to Triple("Поворот", Color(0xFF6750A4), Icons.Rounded.Autorenew),
)
private fun kind(k: String): Triple<String, Color, ImageVector> = EVENT_KINDS[k] ?: EVENT_KINDS["turn"]!!

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(bookId: String, focus: String?, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bc = rememberBookCtx(bookId)
    val prefs = remember { ctx.getSharedPreferences("ai_seen", 0) }
    var lanes by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf(focus.orEmpty()) }
    var searching by rememberSaveable { mutableStateOf(!focus.isNullOrBlank()) }
    var worldOrder by rememberSaveable { mutableStateOf(false) }
    var density by rememberSaveable { mutableIntStateOf(3) }
    var person by rememberSaveable { mutableStateOf<String?>(null) }
    var typesOn by remember { mutableStateOf(EVENT_KINDS.keys.toSet()) }
    var open by remember { mutableStateOf<IEvent?>(null) }
    var edit by remember { mutableStateOf<IEvent?>(null) }
    var adding by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<Int>()) }
    var awayClosed by rememberSaveable { mutableStateOf(false) }
    val lastSeen = remember(bookId) { prefs.getInt("time_$bookId", -1) }
    val look = rememberLook("time")
    ToolScaffold("Хронология", bc?.let { "${it.intel.visibleEvents().size} событий · «${it.entry.title}»" } ?: "", "tool-time", onBack, actions = {
        LookButton("time", bookId)
        IconButton(onClick = { searching = !searching; if (!searching) search = "" }) { Icon(Icons.Rounded.Search, "Поиск") }
        IconButton(onClick = { worldOrder = !worldOrder; toast(ctx, if (worldOrder) "По годам: воспоминания встают на своё место" else "Как в книге") }) {
            Icon(Icons.Rounded.SwapVert, "Порядок", tint = if (worldOrder) MaterialTheme.colorScheme.primary else LocalContentColor.current)
        }
        IconButton(onClick = { bc?.let { share(ctx, it.entry.title, it.intel, worldOrder) } }) { Icon(Icons.Rounded.IosShare, "Конспект") }
    }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        DisposableEffect(bookId) { onDispose { prefs.edit().putInt("time_$bookId", intel.units.indexOfLast { it.doneTo > it.start }).apply() } }
        if (intel.events.isEmpty()) { IntelEmpty(bookId, "Хронология появится, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
        var t by rememberMoment(bookId, intel)
        if (searching) OutlinedTextField(search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Когда Андрей был ранен…") },
            singleLine = true, shape = RoundedCornerShape(28.dp), trailingIcon = { IconButton(onClick = { search = ""; searching = false }) { Icon(Icons.Rounded.Close, "Закрыть") } })
        if (look == 0) SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            SegmentedButton(!lanes, { lanes = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Лента") }
            SegmentedButton(lanes, { lanes = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Дорожки героев") }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("До:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            MomentChip(intel, t, { t = it }, Modifier.padding(start = 8.dp).weight(1f))
        }
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            person?.let { p -> item { InputChip(true, { person = null }, label = { Text("Только: $p") }, trailingIcon = { Icon(Icons.Rounded.Close, null, Modifier.size(16.dp)) }) } }
            items(EVENT_KINDS.toList()) { (k, v) -> FilterChip(k in typesOn, { typesOn = if (k in typesOn && typesOn.size > 1) typesOn - k else typesOn + k }, label = { Text(v.first) },
                leadingIcon = { Icon(v.third, null, Modifier.size(16.dp), tint = v.second) }) }
        }
        val list = intel.visibleEvents().filter { it.unit <= t && it.type in typesOn }
            .filter { e -> person == null || person in e.people }
            .filter { e -> search.isBlank() || (e.title + " " + e.text + " " + e.people.joinToString(" ") + " " + e.date).contains(search, true) }
            .let { l -> if (worldOrder) l.sortedWith(compareBy({ it.year ?: (1e9 + it.unit) }, { it.unit })) else l.sortedWith(compareBy({ it.unit }, { it.id })) }
        if (look > 0) Box(Modifier.weight(1f).padding(top = 6.dp)) { TimelineLookBody(look, intel, list) { open = it } }
        else if (lanes) Lanes(intel, list) { open = it }
        else Box(Modifier.weight(1f)) {
            // room at the end for the bar below, so the last card is never under it
            LazyColumn(contentPadding = PaddingValues(bottom = 150.dp)) {
                if (!awayClosed && t == last && search.isBlank() && lastSeen in 0 until last) {
                    val recent = intel.visibleEvents().filter { it.unit > lastSeen && it.imp >= 2 }.sortedByDescending { it.unit }.take(3)
                    if (recent.isNotEmpty()) item {
                        Surface(Modifier.fillMaxWidth().padding(16.dp, 8.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                            Column(Modifier.padding(14.dp)) {
                                Row { Text("С прошлого раза", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f)); Icon(Icons.Rounded.Close, "Скрыть", Modifier.clip(CircleShape).clickableNoRipple { awayClosed = true }) }
                                recent.forEach { Text("• " + it.title, style = MaterialTheme.typography.bodyMedium) }
                            }
                        }
                    }
                }
                val pins = list.filter { it.pinned }
                if (pins.isNotEmpty() && search.isBlank()) item {
                    Column(Modifier.padding(16.dp, 6.dp)) {
                        Text("★ Закреплённое", style = MaterialTheme.typography.labelLarge)
                        pins.forEach { e -> Surface(onClick = { open = e }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.secondaryContainer, contentColor = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) { Icon(kind(e.type).third, null, tint = kind(e.type).second); Text("  " + e.title) } } }
                    }
                }
                val groups = if (worldOrder) list.groupBy { (it.year?.toInt()?.toString() ?: "Без даты") } else list.groupBy { intel.partTitle(it.unit) }
                val minImp = when (density) { 1 -> 3; 2 -> 2; else -> 1 }
                groups.entries.forEachIndexed { gi, (g, evs) ->
                    stickyHeader(key = "h$gi$g") {
                        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = .96f), modifier = Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(20.dp, 10.dp, 20.dp, 4.dp)) { Text(g, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false)); Text("  ${evs.size}", style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                    val big = evs.filter { it.imp >= minImp || it.pinned || it.mine || search.isNotBlank() || gi in expanded }
                    items(big, key = { it.id }) { e -> EventRow(e, e.unit > lastSeen && lastSeen >= 0, Modifier.animateItem(), { n -> groupColor(intel.people[n]?.group ?: "") }) { open = e } }
                    val small = evs.size - big.size
                    if (small > 0) item(key = "more$gi") {
                        OutlinedButton(onClick = { expanded = expanded + gi }, Modifier.fillMaxWidth().padding(56.dp, 2.dp, 16.dp, 6.dp)) { Text("ещё $small — мелкие события") }
                    }
                }
                if (t == last && last < intel.units.size - 1) item {
                    Surface(Modifier.fillMaxWidth().padding(16.dp), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                        Text("Дальше — ещё ${intel.units.size - 1 - last} частей книги. События появятся, когда дочитаешь.", Modifier.padding(14.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            // a solid bar under the controls, so the list never shows through them
            Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 3.dp) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FilledTonalIconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, "Своё событие") }
                    SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                        listOf("Главное", "Важное", "Всё").forEachIndexed { i, l -> SegmentedButton(density == i + 1, { density = i + 1; expanded = emptySet() }, SegmentedButtonDefaults.itemShape(i, 3), icon = {}) { Text(l, maxLines = 1) } }
                    }
                }
            }
        }
        open?.let { e ->
            CloseableSheet({ open = null }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 0.dp)) {
                    Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(kind(e.type).second), Alignment.Center) { Icon(kind(e.type).third, null, tint = Color.White) }
                    Column(Modifier.padding(start = 10.dp)) {
                        Text(e.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(listOf(kind(e.type).first, e.date, intel.units.getOrNull(e.unit)?.title.orEmpty(), listOf("", "мелкое", "важное", "ключевое")[e.imp]).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (e.text.isNotBlank()) Text(e.text, Modifier.padding(top = 10.dp))
                if (e.people.isNotEmpty()) {
                    Text("Участники", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelMedium)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(e.people) { p ->
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                AssistChip(onClick = { menu = true }, label = { Text(p) }, leadingIcon = { Avatar(p, groupColor(intel.people[p]?.group ?: ""), 22) })
                                DropdownMenu(menu, { menu = false }) {
                                    DropdownMenuItem(text = { Text("Его хронология") }, onClick = { menu = false; person = p; open = null })
                                    DropdownMenuItem(text = { Text("На карте персонажей") }, onClick = { menu = false; open = null; onOpenTool("map", p) })
                                }
                            }
                        }
                    }
                }
                FlowRowButtons {
                    Button(onClick = { intel.units.getOrNull(e.unit)?.let { onOpenAt(it.start) } }) { Text("К месту в книге") }
                    OutlinedButton(onClick = { scope.launch { IntelRepo.get(ctx).edit(bookId) { i -> i.events.firstOrNull { it.id == e.id }?.let { it.pinned = !it.pinned } } }; open = null }) { Text(if (e.pinned) "★ Открепить" else "☆ Закрепить") }
                    OutlinedButton(onClick = { edit = e; open = null }) { Text("Исправить") }
                }
            }
        }
        if (adding || edit != null) EventEditor(intel, edit, onDismiss = { adding = false; edit = null }) { title, text, unit, type, imp, delete ->
            scope.launch {
                IntelRepo.get(ctx).edit(bookId) { i ->
                    val old = edit?.let { o -> i.events.firstOrNull { it.id == o.id } }
                    when {
                        delete && old != null -> old.gone = true
                        old != null -> { old.title = title; old.text = text; old.unit = unit; old.type = type; old.imp = imp; old.mine = true }
                        else -> i.events += IEvent(System.nanoTime(), unit, title, text, type, imp, emptyList(), "", null, mine = true)
                    }
                }
            }
            adding = false; edit = null
        }
    }
}

/** «Лента» drawn for the look previews. */
@Composable
internal fun TimelinePreviewList(intel: Intel, last: Int) {
    Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
        intel.visibleEvents().filter { it.unit <= last }.sortedBy { it.unit }.take(12).forEach { e ->
            EventRow(e, false, Modifier, { n -> groupColor(intel.people[n]?.group ?: "") }) {}
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowButtons(content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
internal fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(interactionSource = null, indication = null, onClick = onClick))

@Composable
private fun EventRow(e: IEvent, fresh: Boolean, modifier: Modifier, colorOf: (String) -> Color, onClick: () -> Unit) {
    val k = kind(e.type)
    val dot = listOf(0, 18, 26, 34)[e.imp]
    Row(modifier.fillMaxWidth().padding(start = 14.dp, end = 16.dp), verticalAlignment = Alignment.Top) {
        Box(Modifier.width(40.dp).padding(top = 12.dp), Alignment.TopCenter) {
            Box(Modifier.size(dot.dp).clip(CircleShape).background(k.second), Alignment.Center) { if (e.imp > 1) Icon(k.third, null, Modifier.size((dot * .55f).dp), tint = Color.White) }
        }
        // one family of colours in light and dark themes alike; the key ones get a stripe of their kind
        Surface(onClick = onClick, shape = RoundedCornerShape(14.dp), color = when (e.imp) { 3 -> MaterialTheme.colorScheme.surfaceContainerHighest; 2 -> MaterialTheme.colorScheme.surfaceContainerHigh; else -> Color.Transparent },
            contentColor = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
            Row(Modifier.height(IntrinsicSize.Min)) {
            if (e.imp == 3) Box(Modifier.width(4.dp).fillMaxHeight().background(k.second))
            Column(Modifier.padding(horizontal = 12.dp, vertical = if (e.imp == 1) 6.dp else 9.dp)) {
                Text(e.title, style = if (e.imp == 3) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium, fontWeight = if (e.imp >= 2) FontWeight.SemiBold else FontWeight.Normal)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (e.date.isNotBlank()) Text(e.date, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (e.vol.isNotBlank()) Text("из «${e.vol}»", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    e.people.take(4).forEach { Avatar(it, colorOf(it), 18) }
                    if (fresh) Badge(containerColor = Color(0xFFE8710A)) { Text("новое") }
                    if (e.mine) Badge(containerColor = Color(0xFF00796B)) { Text("моё") }
                    if (e.pinned) Text("★", color = Color(0xFFB08800))
                }
            }
            }
        }
    }
}

/**
 * «Дорожки героев»: one line per hero who has events here, a column per event with its short title on top,
 * dots where the hero takes part. Tap a column for the event.
 */
@Composable
private fun ColumnScope.Lanes(intel: Intel, list: List<IEvent>, onOpen: (IEvent) -> Unit) {
    val counts = list.flatMap { it.people }.filter { intel.people[it]?.minor != true }.groupingBy { it }.eachCount()
    val people = counts.entries.sortedByDescending { it.value }.map { it.key }.take(10)
    // only events with at least one of the shown heroes
    val cols = list.filter { e -> e.people.any { it in people } }
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    var zoom by remember { mutableFloatStateOf(1f) }
    val step = (64 * zoom).dp
    val laneH = 48.dp
    val head = 96.dp
    if (people.isEmpty()) { Text("Здесь пока нет событий с героями", Modifier.padding(16.dp), color = cs.onSurfaceVariant); return }
    val vScroll = rememberScrollState()
    Row(Modifier.weight(1f).verticalScroll(vScroll)) {
        Column(Modifier.width(104.dp).padding(top = head)) {
            people.forEach { p ->
                Row(Modifier.height(laneH).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p, groupColor(intel.people[p]?.group ?: ""), 24)
                    Column(Modifier.padding(start = 6.dp)) {
                        Text(p.substringBefore(' '), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${counts[p]} соб.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                    }
                }
            }
        }
        Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
            val pad = 16.dp
            Canvas(Modifier.width(step * cols.size + pad * 2).height(head + laneH * people.size).pointerInput(cols, zoom) {
                detectTapGestures { tap ->
                    val i = ((tap.x - pad.toPx()) / step.toPx()).toInt()
                    if (tap.x >= pad.toPx()) cols.getOrNull(i)?.let(onOpen)
                }
            }) {
                val y = { p: String -> head.toPx() + people.indexOf(p) * laneH.toPx() + laneH.toPx() / 2 }
                people.forEach { p -> drawLine(groupColor(intel.people[p]?.group ?: "").copy(alpha = .35f), Offset(0f, y(p)), Offset(size.width, y(p)), 3.dp.toPx()) }
                var lastG = ""
                cols.forEachIndexed { i, e ->
                    val x = pad.toPx() + i * step.toPx() + step.toPx() / 2
                    val g = intel.units.getOrNull(e.unit)?.title ?: ""
                    if (g != lastG) {
                        lastG = g
                        drawLine(cs.outlineVariant, Offset(x - step.toPx() / 2, 0f), Offset(x - step.toPx() / 2, size.height), 1.dp.toPx())
                        val tl = measurer.measure(g, TextStyle(fontSize = 10.sp, color = cs.primary, fontWeight = FontWeight.Bold), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            constraints = androidx.compose.ui.unit.Constraints(maxWidth = (step.toPx() * 4).toInt()))
                        drawText(tl, topLeft = Offset(x - step.toPx() / 2 + 4.dp.toPx(), 2.dp.toPx()))
                    }
                    // the event's short title, slanted so long ones fit
                    val short = e.title.split(' ').take(4).joinToString(" ").let { if (it.length > 22) it.take(21) + "…" else it }
                    val tl = measurer.measure(short, TextStyle(fontSize = 10.sp, color = cs.onSurface))
                    rotate(-50f, pivot = Offset(x, head.toPx() - 6.dp.toPx())) { drawText(tl, topLeft = Offset(x, head.toPx() - 6.dp.toPx() - tl.size.height / 2f)) }
                    val ys = e.people.filter { it in people }.map(y)
                    if (ys.size > 1) drawLine(kind(e.type).second.copy(alpha = .7f), Offset(x, ys.min()), Offset(x, ys.max()), 3.dp.toPx())
                    val r = listOf(0, 7, 10, 13)[e.imp].dp.toPx()
                    ys.forEach { yy -> drawCircle(kind(e.type).second, r, Offset(x, yy)); drawCircle(cs.surface, r, Offset(x, yy), style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx())) }
                }
            }
        }
    }
    Surface(color = cs.surfaceContainer, tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilledTonalIconButton(onClick = { zoom = (zoom / 1.25f).coerceAtLeast(.6f) }) { Icon(Icons.Rounded.Remove, "Отдалить") }
            FilledTonalIconButton(onClick = { zoom = (zoom * 1.25f).coerceAtMost(2f) }) { Icon(Icons.Rounded.Add, "Приблизить") }
            Text("Тап по столбцу — событие. Цвет точки — тип события, как в фильтрах.", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EventEditor(intel: Intel, e: IEvent?, onDismiss: () -> Unit, onSave: (String, String, Int, String, Int, Boolean) -> Unit) {
    var title by remember { mutableStateOf(e?.title ?: "") }
    var text by remember { mutableStateOf(e?.text ?: "") }
    var type by remember { mutableStateOf(e?.type ?: "turn") }
    var imp by remember { mutableIntStateOf(e?.imp ?: 2) }
    val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    var unit by remember { mutableIntStateOf(e?.unit ?: last) }
    CloseableSheet(onDismiss) {
        Text(if (e == null) "Своё событие" else "Исправить событие", style = MaterialTheme.typography.titleMedium)
        Text(if (e == null) "Появится в ленте с пометкой «моё»" else "ИИ ошибся? Твоя версия заменит его", style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Что произошло") })
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Подробнее") }, minLines = 2)
        Text("Часть: " + (intel.units.getOrNull(unit)?.title ?: ""), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium)
        Slider(unit.toFloat(), { unit = it.toInt() }, valueRange = 0f..maxOf(1, last).toFloat())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { EVENT_KINDS.forEach { (k, v) -> FilterChip(type == k, { type = k }, label = { Text(v.first) }) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("мелкое", "важное", "ключевое").forEachIndexed { i, l -> FilterChip(imp == i + 1, { imp = i + 1 }, label = { Text(l) }) } }
        FlowRowButtons {
            Button(onClick = { if (title.isNotBlank()) onSave(title.trim(), text.trim(), unit, type, imp, false) }, enabled = title.isNotBlank()) { Text("Сохранить") }
            if (e != null) OutlinedButton(onClick = { onSave(title, text, unit, type, imp, true) }) { Text("Такого не было") }
        }
    }
}

private fun share(ctx: android.content.Context, title: String, intel: Intel, world: Boolean) {
    val sb = StringBuilder("Хронология «$title»\n")
    var g = ""
    intel.visibleEvents().sortedWith(if (world) compareBy({ it.year ?: 1e9 }, { it.unit }) else compareBy({ it.unit }, { it.id })).forEach { e ->
        val k = intel.units.getOrNull(e.unit)?.title ?: ""
        if (k != g) { sb.append("\n").append(k).append("\n"); g = k }
        sb.append("• ").append(e.title).append(if (e.date.isNotBlank()) " (${e.date})" else "").append("\n")
        if (e.text.isNotBlank()) sb.append("  ").append(e.text).append("\n")
    }
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, sb.toString()), "Конспект хронологии"))
}
