@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import io.github.galis228.materialereader.ui.foldContains
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.IEntry
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRepo
import kotlinx.coroutines.launch

internal val SECTIONS: Map<String, Pair<String, ImageVector>> = linkedMapOf(
    "place" to ("Места" to Icons.Rounded.Place), "idea" to ("Понятия" to Icons.Rounded.Lightbulb), "thing" to ("Предметы" to Icons.Rounded.Category),
    "org" to ("Общества и чины" to Icons.Rounded.AccountBalance), "beast" to ("Существа" to Icons.Rounded.Pets), "word" to ("Старые слова" to Icons.Rounded.Translate),
)

/** The book's reference: places, ideas, things, orders, creatures and old words — everything that isn't a person. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReferenceScreen(bookId: String, focus: String?, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val bc = rememberBookCtx(bookId)
    var q by rememberSaveable { mutableStateOf("") }
    var section by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableIntStateOf(0) }
    var open by remember { mutableStateOf<String?>(focus) }
    var adding by remember { mutableStateOf(false) }
    val look = rememberLook("ref")
    ToolScaffold("Справочник", bc?.let { "«${it.entry.title}» · ${it.intel.entries.size} статей" } ?: "", "tool-ref", onBack, actions = {
        LookButton("ref", bookId)
        IconButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, "Своя статья") }
    }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.entries.isEmpty()) { IntelEmpty(bookId, "Справочник наполнится, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Слово, место, понятие") }, singleLine = true,
            leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(28.dp),
            trailingIcon = { if (q.isNotEmpty()) IconButton(onClick = { q = "" }) { Icon(Icons.Rounded.Close, "Очистить") } })
        val counts = intel.entries.values.groupingBy { it.section }.eachCount()
        LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(section == null, { section = null }, label = { Text("Все") }) }
            items(SECTIONS.filterKeys { (counts[it] ?: 0) > 0 }.toList()) { (k, v) ->
                FilterChip(section == k, { section = if (section == k) null else k }, label = { Text("${v.first} ${counts[k]}") }, leadingIcon = { Icon(v.second, null, Modifier.size(16.dp)) })
            }
        }
        if (look == 0) Row(Modifier.padding(horizontal = 16.dp)) {
            listOf("По алфавиту", "По частоте", "По появлению").forEachIndexed { i, l ->
                TextButton(onClick = { sort = i }) { Text(l, fontWeight = if (sort == i) FontWeight.Bold else FontWeight.Normal) }
            }
        }
        val list = intel.entries.values.filter { section == null || it.section == section }
            .filter { e -> q.isBlank() || (listOf(e.name, e.def) + e.aliases).any { foldContains(it, q) } }
            .let { l -> when (sort) { 1 -> l.sortedByDescending { it.mentions }; 2 -> l.sortedBy { it.first }; else -> l.sortedBy { it.name.lowercase() } } }
        if (look > 0) Box(Modifier.weight(1f)) { ReferenceLookBody(look, intel, list, focus, { open = it }, onOpenAt, onOpenTool) }
        else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            var letter = ""
            list.forEach { e ->
                val l = e.name.take(1).uppercase()
                if (sort == 0 && l != letter) { letter = l; item(key = "L$l") { Text(l, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary) } }
                item(key = e.name) {
                    val alias = if (q.isNotBlank() && !foldContains(e.name, q)) e.aliases.firstOrNull { foldContains(it, q) } else null
                    ListItem(
                        headlineContent = { Text(e.name, fontWeight = FontWeight.SemiBold) },
                        supportingContent = { Column { alias?.let { Text("«$it» → ${e.name}", style = MaterialTheme.typography.labelSmall) }; Text(e.def, maxLines = 2, overflow = TextOverflow.Ellipsis) } },
                        leadingContent = { Icon(SECTIONS[e.section]?.second ?: Icons.Rounded.Lightbulb, null) },
                        trailingContent = { if (e.mine) Badge { Text("моё") } else Text("${e.mentions}", style = MaterialTheme.typography.labelSmall) },
                        modifier = Modifier.animateItem().clickable { open = e.name },
                    )
                }
            }
            if (list.isEmpty()) item {
                Column {
                    Text("Такого нет в прочитанном.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (q.isNotBlank()) intel.person(q)?.let { p -> TextButton(onClick = { onOpenTool("map", p.name) }) { Text("Это персонаж — ${p.name}: открыть на карте") } }
                }
            }
        }
        open?.let { n -> (intel.entry(n))?.let { e -> EntrySheet(bookId, intel, e, onOpen = { open = it }, onOpenAt = onOpenAt, onOpenTool = onOpenTool) { open = null } } }
        if (adding) EntryEditor(bookId, null) { adding = false }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EntrySheet(bookId: String, intel: Intel, e: IEntry, onOpen: (String) -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    var edit by remember { mutableStateOf(false) }
    if (edit) { EntryEditor(bookId, e) { edit = false; onDismiss() }; return }
    CloseableSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 0.dp)) {
            Icon(SECTIONS[e.section]?.second ?: Icons.Rounded.Lightbulb, null, tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.padding(start = 10.dp)) {
                Text(e.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(listOfNotNull(SECTIONS[e.section]?.first, "упоминаний: ${e.mentions}", intel.units.getOrNull(e.first)?.title?.let { "впервые: $it" }).joinToString(" · "), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (e.aliases.isNotEmpty()) Text("Ещё называют: " + e.aliases.joinToString(), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
        Text(e.def, Modifier.padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge)
        e.snippets.take(3).forEach { (u, s) ->
            Surface(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Column(Modifier.padding(10.dp)) { Text("«$s»", fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium); Text(intel.units.getOrNull(u)?.title ?: "", style = MaterialTheme.typography.labelSmall) }
            }
        }
        if (e.people.isNotEmpty() || e.related.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            e.people.forEach { p -> AssistChip(onClick = { onDismiss(); onOpenTool("map", p) }, label = { Text(p) }, leadingIcon = { Avatar(p, groupColor(intel.people[p]?.group ?: ""), 20) }) }
            e.related.filter { intel.entry(it) != null }.forEach { r -> SuggestionChip(onClick = { onOpen(r) }, label = { Text(r) }) }
        }
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (e.section == "place" && intel.place(e.name) != null) FilledTonalButton(onClick = { onDismiss(); onOpenTool("places", e.name) }) { Text("На карте мест") }
            OutlinedButton(onClick = { edit = true }) { Text("Исправить") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryEditor(bookId: String, e: IEntry?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(e?.name ?: "") }
    var def by remember { mutableStateOf(e?.def ?: "") }
    var sec by remember { mutableStateOf(e?.section ?: "idea") }
    CloseableSheet(onDone) {
        Text(if (e == null) "Своя статья" else "Исправить статью", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Название") }, enabled = e == null)
        OutlinedTextField(def, { def = it }, Modifier.fillMaxWidth(), label = { Text("Что это") }, minLines = 2)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { SECTIONS.forEach { (k, v) -> FilterChip(sec == k, { sec = k }, label = { Text(v.first) }) } }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = name.isNotBlank() && def.isNotBlank(), onClick = {
                scope.launch {
                    IntelRepo.get(ctx).edit(bookId) { i ->
                        val have = i.entries[e?.name ?: name.trim()]
                        if (have != null) { have.def = def.trim(); have.section = sec; have.mine = true }
                        else i.entries[name.trim()] = IEntry(name.trim(), sec, HashSet(), def.trim(), i.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0), 0, HashSet(), HashSet(), ArrayList(), mine = true)
                    }
                }
                onDone()
            }) { Text("Сохранить") }
            if (e != null) OutlinedButton(onClick = { scope.launch { IntelRepo.get(ctx).edit(bookId) { it.entries.remove(e.name) } }; onDone() }) { Text("Удалить") }
        }
    }
}
