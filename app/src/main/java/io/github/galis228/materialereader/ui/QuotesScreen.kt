@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.Library
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class Quote(val bookId: String, val title: String, val author: String, val block: Int, val start: Int, val text: String, val note: String, val color: Int, val at: Long)

/** Every highlight from every book in one place: search, filter by book, share all as Markdown. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuotesScreen(onBack: () -> Unit, onOpenAt: (String, Int, Int) -> Unit) {
    val ctx = LocalContext.current
    val library = remember { Library.get(ctx) }
    val books by library.books.collectAsState()
    var quotes by remember { mutableStateOf<List<Quote>?>(null) }
    LaunchedEffect(books.sumOf { it.highlights.size }) {
        quotes = withContext(Dispatchers.IO) {
            books.filter { b -> b.highlights.any { !it.isJournal } && !b.isComic }.flatMap { b ->
                val parsed = runCatching { library.open(b.id) }.getOrNull() ?: return@flatMap emptyList()
                b.highlights.filter { !it.isJournal }.mapNotNull { h ->
                    parsed.blocks.getOrNull(h.block)?.let { Quote(b.id, b.title, b.author, h.block, maxOf(0, h.start), h.text(it.text).trim(), h.note, h.color, h.createdAt) }
                }
            }.sortedByDescending { it.at }
        }
    }
    var q by remember { mutableStateOf("") }
    var book by remember { mutableStateOf<String?>(null) }
    val shown = quotes.orEmpty().filter { (book == null || it.bookId == book) && (q.isBlank() || it.text.contains(q, true) || it.note.contains(q, true) || it.title.contains(q, true)) }
    Scaffold(topBar = {
        TopAppBar(title = { Text("Цитаты") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
            actions = { IconButton(onClick = { share(ctx, markdown(shown), "Мои цитаты") }, enabled = shown.isNotEmpty()) { Icon(Icons.Rounded.Share, "Поделиться всеми (Markdown)") } })
    }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val all = quotes
            if (all == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { LoadingIndicator() }; return@Column }
            if (all.isEmpty()) { Text("Выделяй строки в книгах — все цитаты соберутся здесь.", Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant); return@Column }
            OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(16.dp, 4.dp), singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text("Найти в цитатах") })
            val byBook = all.groupBy { it.bookId }
            androidx.compose.foundation.lazy.LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item { FilterChip(book == null, { book = null }, { Text("Все · ${all.size}") }) }
                items(byBook.entries.toList(), key = { it.key }) { (id, l) -> FilterChip(book == id, { book = if (book == id) null else id }, { Text("${l[0].title.take(24)} · ${l.size}") }) }
            }
            LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                itemsIndexed(shown, key = { i, it -> "${it.bookId}:${it.at}:${it.block}:${it.start}:$i" }) { _, x ->
                    ElevatedCard(onClick = { onOpenAt(x.bookId, x.block, x.start) }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Text("«${x.text}»", fontFamily = FontFamily.Serif, fontStyle = FontStyle.Italic, style = MaterialTheme.typography.bodyLarge)
                            if (x.note.isNotBlank()) Text("✎ " + x.note, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
                            Text(listOf(x.title, x.author).filter { it.isNotBlank() }.joinToString(" · "), Modifier.padding(top = 8.dp),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

private fun markdown(list: List<Quote>) = buildString {
    append("# Мои цитаты\n")
    list.groupBy { it.bookId }.values.forEach { l ->
        append("\n## ").append(l[0].title); if (l[0].author.isNotBlank()) append(" — ").append(l[0].author); append("\n\n")
        l.forEach { x -> append("> ").append(x.text.replace("\n", "\n> ")).append("\n"); if (x.note.isNotBlank()) append("\n").append(x.note).append("\n"); append("\n") }
    }
}
