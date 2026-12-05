@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.IPerson
import io.github.galis228.materialereader.ai.Intel

/*
 * The looks of «Персонажи» besides «Связи»: «Досье» (one hero per page), «Стороны» (for and against the main hero)
 * and «Действующие лица» (a theatre programme). All of them stop at the chosen moment of the book.
 */

private val ALLY = Color(0xFF2E9E6F)
private val FOE = Color(0xFFD0453A)
private val MID = Color(0xFF7D8590)

/** The main hero: the most mentioned person by this moment. */
internal fun mainHero(intel: Intel, t: Int): IPerson? =
    // a book told by «я»: the narrator is the hero
    intel.narrator.takeIf { intel.pov == "first" }?.let { intel.people[it] }?.takeIf { it.first <= t }
        ?: intel.people.values.filter { it.first <= t && !it.cameo }.maxByOrNull { it.mentions }

/** Which side a person is on, seen from [hero]: "hero", "ally", "foe" or "mid". */
internal fun sideOf(intel: Intel, hero: String, p: IPerson, t: Int, rels: List<io.github.galis228.materialereader.ai.IRel>): String {
    if (p.name == hero) return "hero"
    val ties = rels.filter { (it.a == hero && it.b == p.name) || (it.b == hero && it.a == p.name) }
    if (ties.any { it.type == "enemy" }) return "foe"
    if (ties.any { it.type in setOf("family", "love", "friend") }) return "ally"
    // no tie of their own: they side with their family, if that family has taken a side
    val kin = if (p.group.isBlank()) emptyList() else intel.people.values.filter { it.group == p.group && it.name != p.name && it.first <= t }
    val kinTies = rels.filter { r -> kin.any { k -> (r.a == hero && r.b == k.name) || (r.b == hero && r.a == k.name) } }
    if (kinTies.any { it.type == "enemy" }) return "foe"
    if (kinTies.any { it.type in setOf("family", "love", "friend") }) return "ally"
    return if (ties.isNotEmpty()) "ally" else "mid"
}

/** Dots over the parts of the book: filled where the person appears, dashed where the reader hasn't been yet. */
@Composable
internal fun PartDots(intel: Intel, p: IPerson, t: Int, size: Int = 9, gap: Int = 4) {
    val total = intel.units.size.coerceAtMost(24)
    Row(horizontalArrangement = Arrangement.spacedBy(gap.dp), verticalAlignment = Alignment.CenterVertically) {
        for (u in 0 until total) {
            val locked = u > t
            val on = !locked && (u in p.units || u == p.first)
            Box(Modifier.size(size.dp).clip(CircleShape).then(
                when {
                    locked -> Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    on -> Modifier.background(groupColor(p.group))
                    else -> Modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest)
                }))
        }
    }
}

/**
 * The body of «Персонажи» for a look other than «Связи» (and for its preview).
 * [center] is the person the dossier shows; [onCenter] moves it.
 */
@Composable
fun PeopleLookBody(look: Int, bookId: String, intel: Intel, t: Int, center: String?, onCenter: (String) -> Unit,
                   onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    var sheet by remember { mutableStateOf<String?>(null) }
    when (look) {
        1 -> Dossier(bookId, intel, t, center, onCenter, onOpenTool)
        2 -> Sides(bookId, intel, t) { sheet = it }
        3 -> Cast(bookId, intel, t) { sheet = it }
        else -> FocusPreview(bookId, intel, t, onOpenAt)
    }
    sheet?.let { n -> intel.people[n]?.let { p -> PersonCard(bookId, intel, p, t, onOpenTool) { sheet = null } } }
}

/** A person in short, from «Стороны» and «Действующие лица». */
@Composable
private fun PersonCard(bookId: String, intel: Intel, p: IPerson, t: Int, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    var fix by remember { mutableStateOf(false) }
    if (fix) { PersonFixSheet(bookId, intel, p.name) { fix = false; onDismiss() }; return }
    val rels = remember(intel, t) { intel.relsAt(t) }
    CloseableSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.name, groupColor(p.group), 52)
            Column(Modifier.padding(start = 12.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(listOfNotNull(p.group.takeIf { it.isNotBlank() }, "${p.mentions} упоминаний", p.vol.takeIf { it.isNotBlank() }?.let { "знаком по «$it»" }).joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (p.about.isNotBlank()) Text(p.about, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
        Box(Modifier.padding(top = 12.dp)) { PartDots(intel, p, t, 12, 5) }
        val ties = tiesOf(intel, p.name, rels)
        if (ties.isNotEmpty()) FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ties.forEach { (o, w) -> AssistChip(onClick = {}, label = { Text("${o.substringBefore(' ')} · $w", maxLines = 1) }, leadingIcon = { Avatar(o, groupColor(intel.people[o]?.group ?: ""), 22) }) }
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onDismiss(); onOpenTool("time", p.name) }) { Text("Его события") }
            OutlinedButton(onClick = { fix = true }) { Text("Исправить") }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Dossier(bookId: String, intel: Intel, t: Int, center: String?, onCenter: (String) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val list = remember(intel, t) { intel.people.values.filter { it.first <= t && !it.minor && !it.cameo }.sortedByDescending { it.mentions } }
    if (list.isEmpty()) { Text("Пока никого", Modifier.padding(16.dp)); return }
    val start = list.indexOfFirst { it.name == center }.coerceAtLeast(0)
    val pager = rememberPagerState(start) { list.size }
    val strip = rememberLazyListState()
    LaunchedEffect(center, list) { list.indexOfFirst { it.name == center }.takeIf { it >= 0 && it != pager.currentPage }?.let { pager.animateScrollToPage(it) } }
    LaunchedEffect(pager.currentPage) { strip.animateScrollToItem((pager.currentPage - 2).coerceAtLeast(0)) }
    val rels = remember(intel, t) { intel.relsAt(t) }
    val hero = mainHero(intel, t)?.name ?: ""
    var fix by remember { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        LazyRow(state = strip, contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(list, key = { _, p -> p.name }) { i, p ->
                val on = i == pager.currentPage
                Box(Modifier.clip(CircleShape).border(3.dp, if (on) groupColor(p.group) else Color.Transparent, CircleShape).padding(3.dp)
                    .clickable { onCenter(p.name) }) { Avatar(p.name, groupColor(p.group), 40, Modifier.then(if (on) Modifier else Modifier.background(Color.Transparent))) }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp), pageSpacing = 12.dp, key = { list[it].name }) { i ->
            val p = list[i]
            val side = sideOf(intel, hero, p, t, rels)
            val events = intel.visibleEvents().filter { it.unit <= t && p.name in it.people }.sortedBy { it.unit }
            val ties = tiesOf(intel, p.name, rels)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
                Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Column {
                        Box(Modifier.fillMaxWidth().height(80.dp).background(Brush.linearGradient(listOf(groupColor(p.group).copy(alpha = .85f), groupColor(p.group).copy(alpha = .3f)))))
                        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp).offset(y = (-40).dp)) {
                            Box(Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp)
                                .combinedClickable(onClick = {}, onLongClick = { fix = p.name })) { Avatar(p.name, groupColor(p.group), 76) }
                            Text(p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                            Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val (sl, sc) = when (side) { "hero" -> "Главный герой" to MaterialTheme.colorScheme.primary; "ally" -> "На стороне ${hero.substringBefore(' ')}" to ALLY; "foe" -> "Против ${hero.substringBefore(' ')}" to FOE; else -> "Сам по себе" to MID }
                                SideChip(sl, sc)
                                if (p.group.isNotBlank()) SideChip(p.group, groupColor(p.group))
                                if (p.vol.isNotBlank()) SideChip("из «${p.vol}»", MaterialTheme.colorScheme.tertiary)
                                if (p.name == intel.narrator && intel.pov == "first") SideChip("рассказчик · «я»", MaterialTheme.colorScheme.secondary)
                            }
                            if (p.about.isNotBlank()) Text(p.about, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
                            if (p.note.isNotBlank()) Text("✎ " + p.note, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                            Text("ПО ЧАСТЯМ КНИГИ · ${p.mentions} упоминаний", Modifier.padding(top = 14.dp, bottom = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            PartDots(intel, p, t, 13, 5)
                            if (t < intel.units.size - 1) Text("Пустые кружки — части, которые ты ещё не читал", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (events.isNotEmpty()) {
                    Text("С ЕГО УЧАСТИЕМ", Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    events.forEach { e ->
                        val k = EVENT_KINDS[e.type] ?: EVENT_KINDS["turn"]!!
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onOpenTool("time", e.title) }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(30.dp).clip(CircleShape).background(k.second), Alignment.Center) { Icon(k.third, null, Modifier.size(16.dp), tint = Color.White) }
                            Column(Modifier.padding(start = 10.dp)) {
                                Text(e.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Text(intel.partTitle(e.unit), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
                if (ties.isNotEmpty()) {
                    Text("СВЯЗИ", Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ties.forEach { (o, w) ->
                            AssistChip(onClick = { onCenter(o) }, label = { Text("${o.substringBefore(' ')} · $w", maxLines = 1) },
                                leadingIcon = { Avatar(o, groupColor(intel.people[o]?.group ?: ""), 22) })
                        }
                    }
                }
            }
        }
    }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
}

@Composable
private fun SideChip(text: String, c: Color) {
    Surface(shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, c), color = Color.Transparent) {
        Text(text, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = c, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Sides(bookId: String, intel: Intel, t: Int, onCenter: (String) -> Unit) {
    val rels = remember(intel, t) { intel.relsAt(t) }
    val hero = mainHero(intel, t) ?: return
    val people = remember(intel, t) { intel.people.values.filter { it.first <= t && !it.minor && !it.cameo && it.name != hero.name }.sortedByDescending { it.mentions } }
    val bySide = people.groupBy { sideOf(intel, hero.name, it, t, rels) }
    val allies = bySide["ally"].orEmpty(); val foes = bySide["foe"].orEmpty(); val mid = bySide["mid"].orEmpty()
    var fix by remember { mutableStateOf<String?>(null) }
    @Composable
    fun Person(p: IPerson, c: Color) {
        val w = tiesOf(intel, p.name, rels.filter { it.a == hero.name || it.b == hero.name }).firstOrNull { it.first == hero.name }?.second
        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
            .clip(RoundedCornerShape(14.dp)).combinedClickable(onClick = { onCenter(p.name) }, onLongClick = { fix = p.name })) {
            Row(Modifier.height(IntrinsicSize.Min)) {
                Box(Modifier.width(3.dp).fillMaxHeight().background(c))
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(p.name, groupColor(p.group), 30)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(p.name.substringBefore(' '), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(w?.let { "для ${hero.name.substringBefore(' ')}: $it" } ?: p.group.ifBlank { "—" }, style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
                            if (p.first == t && t > 0) Text(" · новый", style = MaterialTheme.typography.labelSmall, color = Color(0xFFE8710A), maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    @Composable
    fun Column_(title: String, c: Color, list: List<IPerson>, modifier: Modifier) {
        Surface(modifier, shape = RoundedCornerShape(22.dp), color = c.copy(alpha = .12f)) {
            Column(Modifier.padding(10.dp)) {
                Row(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)) {
                    Text(title, color = c, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${list.size}", color = c, fontWeight = FontWeight.Bold)
                }
                if (list.isEmpty()) Text("никого", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
                list.forEach { Person(it, c) }
            }
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 24.dp)) {
        Column(Modifier.fillMaxWidth().clickable { onCenter(hero.name) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Avatar(hero.name, groupColor(hero.group), 64)
            Text(hero.name, Modifier.padding(top = 6.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Text("в центре конфликта", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val total = (allies.size + foes.size).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).height(10.dp).clip(RoundedCornerShape(5.dp))) {
            if (allies.isNotEmpty()) Box(Modifier.weight(allies.size.toFloat()).fillMaxHeight().background(ALLY))
            if (allies.isNotEmpty() && foes.isNotEmpty()) Spacer(Modifier.width(3.dp))
            if (foes.isNotEmpty()) Box(Modifier.weight(foes.size.toFloat()).fillMaxHeight().background(FOE))
            if (allies.isEmpty() && foes.isEmpty()) Box(Modifier.fillMaxSize().background(MID))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp)) {
            Text("Союзников ${allies.size * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("Врагов ${foes.size * 100 / total}%", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column_("За ${hero.name.substringBefore(' ')}", ALLY, allies, Modifier.weight(1f))
            Column_("Против", FOE, foes, Modifier.weight(1f))
        }
        if (mid.isNotEmpty()) Column_("Сами по себе", MID, mid, Modifier.fillMaxWidth().padding(top = 8.dp))
        Text("Сторона считается по связям с главным героем на выбранный момент книги. Сдвинь момент — состав поменяется. Тап — досье, долгое нажатие — исправить.",
            Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Cast(bookId: String, intel: Intel, t: Int, onCenter: (String) -> Unit) {
    val people = remember(intel, t) { intel.people.values.filter { it.first <= t && !it.cameo } }
    val groups = remember(people) {
        val fam = people.filter { !it.minor && it.group.isNotBlank() }.groupBy { it.group }.toList().sortedByDescending { (_, m) -> m.sumOf { it.mentions } }
        fam + listOfNotNull(people.filter { !it.minor && it.group.isBlank() }.takeIf { it.isNotEmpty() }?.let { "" to it },
            people.filter { it.minor }.takeIf { it.isNotEmpty() }?.let { "\u0000" to it })
    }
    var fix by remember { mutableStateOf<String?>(null) }
    val dark = MaterialTheme.colorScheme.surface.let { (it.red + it.green + it.blue) / 3f < .5f }
    val paper = if (dark) Color(0xFF1E1D21) else Color(0xFFFBF8F1)
    val ink = if (dark) Color(0xFFD8D4CC) else Color(0xFF1F1F1F)
    LazyColumn(contentPadding = PaddingValues(16.dp, 4.dp, 16.dp, 24.dp)) {
        item {
            Surface(shape = RoundedCornerShape(6.dp), color = paper, contentColor = ink, shadowElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp)) {
                    Text("ДЕЙСТВУЮЩИЕ ЛИЦА", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, fontFamily = FontFamily.Serif, letterSpacing = 4.sp, fontSize = 14.sp)
                    Box(Modifier.padding(top = 8.dp, bottom = 4.dp).align(Alignment.CenterHorizontally).width(60.dp).height(1.dp).background(ink.copy(alpha = .4f)))
                    groups.forEach { (g, members) ->
                        val title = when (g) { "" -> "ПРОЧИЕ"; "\u0000" -> "ЭПИЗОДИЧЕСКИЕ"; else -> g.uppercase() }
                        Text(title, Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 4.dp), textAlign = TextAlign.Center, fontFamily = FontFamily.Serif,
                            letterSpacing = 2.sp, fontSize = 12.sp, color = if (g.isBlank() || g == "\u0000") ink.copy(alpha = .6f) else groupColor(g))
                        members.sortedByDescending { it.mentions }.forEach { p ->
                            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).combinedClickable(onClick = { onCenter(p.name) }, onLongClick = { fix = p.name }).padding(vertical = 6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.name, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (p.first == t && t > 0) Surface(shape = RoundedCornerShape(6.dp), color = Color(0xFFE8710A), modifier = Modifier.padding(end = 6.dp)) {
                                        Text("новый", Modifier.padding(horizontal = 5.dp, vertical = 1.dp), color = Color.White, fontSize = 10.sp)
                                    }
                                    PartDots(intel, p, t, 6, 3)
                                }
                                if (p.about.isNotBlank()) Text(p.about.replaceFirstChar { it.lowercase() }, fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, fontSize = 13.5.sp,
                                    color = ink.copy(alpha = .75f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(color = ink.copy(alpha = .12f))
                        }
                    }
                    Text("Точки справа — в каких частях герой появляется", Modifier.fillMaxWidth().padding(top = 14.dp), textAlign = TextAlign.Center,
                        fontSize = 12.sp, color = ink.copy(alpha = .55f), fontFamily = FontFamily.Serif)
                }
            }
        }
    }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
}
