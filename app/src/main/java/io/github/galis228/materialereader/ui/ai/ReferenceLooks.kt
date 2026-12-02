package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.IEntry
import io.github.galis228.materialereader.ai.Intel
import kotlinx.coroutines.launch

/*
 * The looks of «Справочник» besides «Статьи»: «Алфавит» (an index like at the back of a book, letters down the side)
 * and «Вики» (one article on the whole screen, everything it mentions a link).
 */

@Composable
fun ReferenceLookBody(look: Int, intel: Intel, list: List<IEntry>, focus: String?, onOpen: (String) -> Unit, onOpenAt: (Int) -> Unit = {}, onOpenTool: (String, String?) -> Unit = { _, _ -> }) {
    if (list.isEmpty()) { Text("Такого нет в прочитанном.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return }
    when (look) {
        1 -> AlphaIndex(intel, list, onOpen)
        2 -> Wiki(intel, list, focus, onOpenAt, onOpenTool)
        else -> Column(Modifier.fillMaxSize()) {
            list.take(12).forEach { e ->
                ListItem(headlineContent = { Text(e.name, fontWeight = FontWeight.SemiBold) }, supportingContent = { Text(e.def, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    leadingContent = { Icon(SECTIONS[e.section]?.second ?: Icons.Rounded.Lightbulb, null) })
            }
        }
    }
}

@Composable
private fun AlphaIndex(intel: Intel, list: List<IEntry>, onOpen: (String) -> Unit) {
    val sorted = remember(list) { list.sortedBy { it.name.lowercase() } }
    val letters = remember(sorted) { sorted.map { it.name.take(1).uppercase() }.distinct() }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // the position of each letter's header in the list
    val index = remember(sorted) {
        val m = LinkedHashMap<String, Int>(); var i = 0; var last = ""
        sorted.forEach { e -> val l = e.name.take(1).uppercase(); if (l != last) { m[l] = i; i++; last = l }; i++ }
        m
    }
    Row(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), state = state, contentPadding = PaddingValues(16.dp, 4.dp, 8.dp, 24.dp)) {
            var last = ""
            sorted.forEach { e ->
                val l = e.name.take(1).uppercase()
                if (l != last) { last = l; item(key = "L$l") { Text(l, Modifier.padding(top = 12.dp, bottom = 2.dp), style = MaterialTheme.typography.headlineSmall, fontFamily = FontFamily.Serif, color = MaterialTheme.colorScheme.primary) } }
                item(key = e.name) {
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onOpen(e.name) }.padding(vertical = 5.dp)) {
                        Text(buildAnnotatedString {
                            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(e.name) }
                            append(" — "); append(e.def)
                        }, fontFamily = FontFamily.Serif, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        val first = intel.units.getOrNull(e.first)?.title
                        Text(listOfNotNull(first?.let { "впервые: $it" }, "упом. ${e.mentions}").joinToString(" · "), style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, fontStyle = FontStyle.Italic, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        // the letters down the right side, like the thumb index of a dictionary
        Column(Modifier.fillMaxHeight().width(30.dp).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            letters.forEach { l ->
                Text(l, Modifier.clip(CircleShape).clickable { index[l]?.let { scope.launch { state.animateScrollToItem(it) } } }.padding(horizontal = 6.dp, vertical = 3.dp),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Wiki(intel: Intel, list: List<IEntry>, focus: String?, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    var cur by remember(focus) { mutableStateOf(focus?.let { intel.entry(it)?.name } ?: list.maxByOrNull { it.mentions }?.name) }
    val history = remember { mutableStateListOf<String>() }
    val e = cur?.let { intel.entry(it) } ?: list.first()
    fun go(n: String) { if (n != e.name) { history.add(e.name); cur = n } }
    Column(Modifier.fillMaxSize()) {
        // every article in a row of chips: jump anywhere
        LazyRow(contentPadding = PaddingValues(16.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (history.isNotEmpty()) item { AssistChip(onClick = { cur = history.removeAt(history.size - 1) }, label = { Text("← Назад") }) }
            items(list.sortedByDescending { it.mentions }.take(30), key = { it.name }) { x -> FilterChip(x.name == e.name, { go(x.name) }, label = { Text(x.name, maxLines = 1) }) }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 12.dp, 20.dp, 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(SECTIONS[e.section]?.second ?: Icons.Rounded.Lightbulb, null, tint = MaterialTheme.colorScheme.primary)
                Text("  " + (SECTIONS[e.section]?.first ?: "Статья"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            }
            Text(e.name, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.displaySmall, fontFamily = FontFamily.Serif)
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            if (e.aliases.isNotEmpty()) Text("Ещё называют: " + e.aliases.joinToString(), style = MaterialTheme.typography.bodySmall, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.onSurfaceVariant)
            // the definition, with every other article it names as a link
            val others = remember(intel) { intel.entries.values.map { it.name }.filter { it.length > 3 } }
            val text = e.def
            val linkColor = MaterialTheme.colorScheme.primary
            val ann = remember(text, others, e.name) {
                buildAnnotatedString {
                    append(text)
                    others.filter { it != e.name }.forEach { o ->
                        val i = text.indexOf(o, ignoreCase = true)
                        if (i >= 0) addLink(androidx.compose.ui.text.LinkAnnotation.Clickable(o, androidx.compose.ui.text.TextLinkStyles(SpanStyle(color = linkColor, fontWeight = FontWeight.SemiBold))) { go(o) }, i, i + o.length)
                    }
                }
            }
            Text(ann, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Serif)
            val first = intel.units.getOrNull(e.first)
            Surface(Modifier.padding(top = 14.dp).fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.padding(14.dp)) {
                    Text("Сводка", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    Text("Впервые: ${first?.title ?: "—"}", style = MaterialTheme.typography.bodySmall)
                    Text("Упоминаний: ${e.mentions}", style = MaterialTheme.typography.bodySmall)
                    if (e.mine) Text("Твоя статья", style = MaterialTheme.typography.bodySmall)
                }
            }
            e.snippets.take(3).forEach { (u, sn) ->
                Surface(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Column(Modifier.padding(10.dp)) { Text("«$sn»", fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyMedium); Text(intel.units.getOrNull(u)?.title ?: "", style = MaterialTheme.typography.labelSmall) }
                }
            }
            if (e.people.isNotEmpty()) {
                Text("Люди", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    e.people.forEach { p -> AssistChip(onClick = { onOpenTool("map", p) }, label = { Text(p) }, leadingIcon = { Avatar(p, groupColor(intel.people[p]?.group ?: ""), 20) }) }
                }
            }
            val rel = e.related.filter { intel.entry(it) != null }
            if (rel.isNotEmpty()) {
                Text("См. также", Modifier.padding(top = 14.dp), style = MaterialTheme.typography.titleSmall)
                rel.forEach { r -> Text("→ $r", Modifier.clip(RoundedCornerShape(6.dp)).clickable { go(intel.entry(r)!!.name) }.padding(vertical = 4.dp),
                    color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge) }
            }
        }
    }
}
