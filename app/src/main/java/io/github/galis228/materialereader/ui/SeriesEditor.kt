package io.github.galis228.materialereader.ui

import android.widget.Toast
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.BookEntry
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.parse.NaturalOrder
import kotlinx.coroutines.launch

/**
 * «Серия»: books joined into one series in the order of the story. Picked in the library (several at once) or from
 * a book's menu; the order is changed by dragging a book (long press) or with the arrows. The AI then remembers the
 * earlier volumes when it reads the next one.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesEditorSheet(startIds: Collection<String>, onOpenBook: ((String) -> Unit)? = null, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val library = remember { Library.get(ctx) }
    val books by library.books.collectAsState()
    val start = remember { books.filter { it.id in startIds } }
    // the series these books already belong to (the most common one), and all its other books
    val existing = remember { start.map { it.series.trim() }.filter { it.isNotBlank() }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: "" }
    var name by remember { mutableStateOf(existing.ifBlank { io.github.galis228.materialereader.data.SeriesGuess.nameFor(start) }) }
    // a series that exists is edited in place: every change is kept at once; a new one is a short card with «Готово»
    val live = existing.isNotBlank()
    var expanded by remember { mutableStateOf(live) }
    val order = remember {
        val inSeries = if (existing.isBlank()) emptyList() else library.seriesBooks(existing).map { it.id }
        val rest = io.github.galis228.materialereader.data.SeriesGuess.smartOrder(start.filter { it.id !in inSeries }).map { it.id }
        mutableStateListOf(*(inSeries + rest).toTypedArray())
    }
    val removed = remember { mutableStateListOf<String>() }
    var adding by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowPx = with(LocalDensity.current) { 76.dp.toPx() }
    val others = remember(existing) { library.allSeries().keys.filter { !it.equals(existing, true) } }
    if (live) LaunchedEffect(Unit) {
        snapshotFlow { order.toList() to removed.toList() }.collect { (o, r) -> if (o.isNotEmpty()) library.setSeries(existing, o, r.filter { it !in o }) }
    }
    fun finish() {
        val ids = order.toList(); val rm = removed.filter { it !in ids }
        scope.launch {
            if (live && !name.trim().equals(existing, true) && name.isNotBlank()) library.setSeries(name, ids, rm)
            else if (!live) library.setSeries(name, ids, rm)
            io.github.galis228.materialereader.ai.IntelRepo.get(ctx).touch()
        }
        if (!live) Toast.makeText(ctx, "Серия «${name.trim()}»: ${ids.size} " + if (ids.size % 10 == 1 && ids.size % 100 != 11) "книга" else if (ids.size % 10 in 2..4 && ids.size % 100 !in 12..14) "книги" else "книг", Toast.LENGTH_SHORT).show()
        onDismiss()
    }

    XSheet(onDismissRequest = { if (live) finish() else onDismiss() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
            Text(if (live) "Серия · ${order.size} " + (if (order.size in 2..4) "книги" else "книг") else "Новая серия", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
            Text(if (live) "Порядок — как идут события. Перетаскивай книги, изменения сохраняются сразу." else "Название и порядок я подобрал сам. Всё верно — жми «Готово».",
                Modifier.padding(20.dp, 4.dp, 20.dp, 10.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth().padding(horizontal = 20.dp), label = { Text("Название серии") }, singleLine = true)
            if (others.isNotEmpty()) Row(Modifier.padding(start = 16.dp, top = 6.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("или в готовую:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(others) { s -> SuggestionChip(onClick = {
                        name = s
                        library.seriesBooks(s).map { it.id }.filter { it !in order }.reversed().forEach { order.add(0, it) }
                    }, label = { Text(s, maxLines = 1) }) }
                }
            }
            if (!expanded) {
                Column(Modifier.padding(20.dp, 14.dp, 20.dp, 0.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    order.forEachIndexed { i, id ->
                        val b = books.firstOrNull { it.id == id } ?: return@forEachIndexed
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${i + 1}.", Modifier.width(26.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                            Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    TextButton(onClick = { expanded = true }, contentPadding = PaddingValues(0.dp)) { Text("Не тот порядок? Изменить") }
                }
                Button(onClick = { finish() }, enabled = name.isNotBlank() && order.isNotEmpty(), modifier = Modifier.fillMaxWidth().padding(20.dp, 8.dp, 20.dp, 0.dp).height(52.dp)) { Text("Готово") }
                return@Column
            }
            Row(Modifier.padding(20.dp, 12.dp, 12.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Порядок · ${order.size}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    val by = order.mapNotNull { id -> books.firstOrNull { it.id == id } }.sortedWith { a, b -> NaturalOrder.compare(a.title, b.title) }.map { it.id }
                    order.clear(); order.addAll(by)
                }) { Text("По названию") }
                TextButton(onClick = { adding = true }) { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)); Text(" Книги") }
            }
            Text("Удерживай книгу, чтобы перетащить, или жми стрелки", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.heightIn(max = 420.dp).padding(top = 6.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                itemsIndexed(order, key = { _, id -> id }) { i, id ->
                    val b = books.firstOrNull { it.id == id } ?: return@itemsIndexed
                    val me = dragging == id
                    val lift by animateDpAsState(if (me) 8.dp else 0.dp, label = "lift")
                    Surface(
                        Modifier.fillMaxWidth().height(72.dp).padding(vertical = 2.dp)
                            .graphicsLayer { if (me) translationY = dragOffset }
                            .then(if (me) Modifier else Modifier.animateItem())
                            .pointerInput(id) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = { dragging = id; dragOffset = 0f },
                                    onDragEnd = { dragging = null; dragOffset = 0f },
                                    onDragCancel = { dragging = null; dragOffset = 0f },
                                ) { ch, d ->
                                    ch.consume(); dragOffset += d.y
                                    val k = order.indexOf(id)
                                    // past half a row: swap with the neighbour, keep the finger where it is
                                    if (dragOffset > rowPx / 2 && k < order.size - 1) { order.removeAt(k); order.add(k + 1, id); dragOffset -= rowPx }
                                    else if (dragOffset < -rowPx / 2 && k > 0) { order.removeAt(k); order.add(k - 1, id); dragOffset += rowPx }
                                }
                            },
                        shape = RoundedCornerShape(16.dp), tonalElevation = lift, shadowElevation = lift,
                        color = if (me) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(Modifier.padding(start = 8.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                                Text("${i + 1}", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                            }
                            BookCover(b, Modifier.padding(start = 10.dp).width(36.dp).height(54.dp), corner = 4.dp, titleSize = 6)
                            Column(Modifier.weight(1f).padding(horizontal = 10.dp).then(if (onOpenBook != null) Modifier.clickable { onDismiss(); onOpenBook(b.id) } else Modifier)) {
                                Text(b.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                if (onOpenBook != null) Text(when { b.finished -> "прочитана"; b.started -> "${(b.progress * 100).toInt()}% · читать"; else -> "читать" },
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                else if (b.author.isNotBlank()) Text(b.author, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Column {
                                IconButton(onClick = { if (i > 0) { order.removeAt(i); order.add(i - 1, id) } }, Modifier.size(32.dp), enabled = i > 0) { Icon(Icons.Rounded.KeyboardArrowUp, "Раньше") }
                                IconButton(onClick = { if (i < order.size - 1) { order.removeAt(i); order.add(i + 1, id) } }, Modifier.size(32.dp), enabled = i < order.size - 1) { Icon(Icons.Rounded.KeyboardArrowDown, "Позже") }
                            }
                            IconButton(onClick = { order.remove(id); removed += id }) { Icon(Icons.Rounded.Close, "Убрать из серии") }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(20.dp, 12.dp, 20.dp, 0.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (existing.isNotBlank()) TextButton(onClick = {
                    scope.launch { library.setSeries("", emptyList(), (order + removed).toSet()) }
                    Toast.makeText(ctx, "Серия «$existing» распущена", Toast.LENGTH_SHORT).show(); onDismiss()
                }) { Text("Распустить", color = MaterialTheme.colorScheme.error) }
                Spacer(Modifier.weight(1f))
                if (!live) TextButton(onClick = onDismiss) { Text("Отмена") }
                Button(enabled = name.isNotBlank() && order.size >= 1, onClick = { finish() }) { Text("Готово") }
            }
        }
    }
    if (adding) AddBooksDialog(books.filter { it.id !in order && !it.isComic }, onDismiss = { adding = false }) { picked -> order.addAll(picked); removed.removeAll(picked); adding = false }
}

@Composable
private fun AddBooksDialog(books: List<BookEntry>, onDismiss: () -> Unit, onAdd: (List<String>) -> Unit) {
    var q by remember { mutableStateOf("") }
    val picked = remember { mutableStateListOf<String>() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Добавить книги") }, text = {
        Column {
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Название или автор") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
            LazyColumn(Modifier.heightIn(max = 360.dp).padding(top = 8.dp)) {
                items(books.filter { q.isBlank() || it.title.contains(q, true) || it.author.contains(q, true) }, key = { it.id }) { b ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { if (b.id in picked) picked.remove(b.id) else picked.add(b.id) }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(b.id in picked, null)
                        Column(Modifier.padding(start = 6.dp)) {
                            Text(b.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(b.author, b.series.takeIf { it.isNotBlank() }?.let { "серия: $it" } ?: "").filter { it.isNotBlank() }.joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }, confirmButton = { TextButton(enabled = picked.isNotEmpty(), onClick = { onAdd(picked.toList()) }) { Text("Добавить ${picked.size}") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}
