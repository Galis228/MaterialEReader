package io.github.galis228.materialereader.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.Word
import io.github.galis228.materialereader.data.Words
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WordsScreen(onBack: () -> Unit, onQuotes: () -> Unit = {}, onOpenAt: (String, Int) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    val words = remember { Words.get(ctx) }
    val all by words.all.collectAsState()
    val scope = rememberCoroutineScope()
    var toDelete by remember { mutableStateOf<Word?>(null) }
    var onlyNotes by remember { mutableStateOf(false) }
    var book by remember { mutableStateOf<String?>(null) }
    var gathering by remember { mutableStateOf(false) }
    // every book's footnotes, for books read before this feature existed
    fun gatherAll() {
        gathering = true
        scope.launch {
            val lib = io.github.galis228.materialereader.data.Library.get(ctx)
            var n = 0
            for (b in lib.books.value.filter { !it.isComic }) n += runCatching {
                io.github.galis228.materialereader.data.FootnoteWords.collect(ctx, b.id, lib.open(b.id), b.title)
            }.getOrDefault(0)
            gathering = false
            android.widget.Toast.makeText(ctx, if (n > 0) "Новых слов из сносок: $n" else "Новых слов в сносках не нашлось", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    Scaffold(topBar = {
        TopAppBar(title = { Text("Слова") }, navigationIcon = { if (!LocalInTab.current) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
            actions = { TextButton(onClick = onQuotes) { Text("Цитаты") } })
    }) { pad ->
        if (all.isEmpty()) {
            Box(Modifier.padding(pad).fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.Rounded.School, null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
                    Text("Карточек пока нет", style = MaterialTheme.typography.titleLarge)
                    Text("Во время чтения нажми и подержи слово, затем «В карточки». Здесь соберутся слова с переводом и предложением из книги.",
                        textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            return@Scaffold
        }
        LazyColumn(Modifier.padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val books = all.flatMap { it.book.split("; ") }.filter { it.isNotBlank() }.distinct()
            val shown = all.filter { w -> (!onlyNotes || w.source == "footnote") && (book == null || book in w.book.split("; ")) }
            item {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item { androidx.compose.material3.FilterChip(onlyNotes, { onlyNotes = !onlyNotes }, { Text("Из сносок · ${all.count { it.source == "footnote" }}") }) }
                    items(books.size) { i -> val b = books[i]; androidx.compose.material3.FilterChip(book == b, { book = if (book == b) null else b }, { Text(b, maxLines = 1, overflow = TextOverflow.Ellipsis) }) }
                }
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Слов: ${shown.size}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = { gatherAll() }, enabled = !gathering) { Text(if (gathering) "Собираю…" else "Собрать из сносок всех книг") }
                }
            }
            items(shown, key = { it.id }) { w ->
                Column(Modifier.fillMaxWidth().combinedClickable(onClick = { if (w.bookId.isNotEmpty() && w.block >= 0) onOpenAt(w.bookId, w.block) }, onLongClick = { toDelete = w }).padding(vertical = 6.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(w.word, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        if (w.translation.isNotEmpty()) Text("  —  ${w.translation}", style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(w.context, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(listOf(w.lang.takeIf { it.isNotEmpty() }, if (w.source == "footnote") "из сноски" else null, w.book).filterNotNull().joinToString(" · "),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    toDelete?.let { w ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить «${w.word}»?") },
            confirmButton = { TextButton(onClick = { scope.launch { words.remove(w.id) }; toDelete = null }) { Text("Удалить") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } },
        )
    }
}

