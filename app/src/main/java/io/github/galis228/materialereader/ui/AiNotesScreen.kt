@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import kotlinx.coroutines.launch
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.AiHistory
import io.github.galis228.materialereader.ai.AiNote
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.ui.ai.sharedTool

private val dateFmt = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale.forLanguageTag("ru"))

/**
 * The «ИИ» tab: the books the AI knows (or could read with you), each growing into its AI page,
 * and what it knows about you as a reader.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiTabScreen(onBook: (String) -> Unit, onModels: () -> Unit, onOpenAt: (String, Int) -> Unit) {
    val ctx = LocalContext.current
    val all by remember { AiHistory.get(ctx) }.all.collectAsState()
    val books by remember { Library.get(ctx) }.books.collectAsState()
    val repo = remember { io.github.galis228.materialereader.ai.IntelRepo.get(ctx) }
    val version by repo.version.collectAsState()
    val progress by repo.progress.collectAsState()
    val known = remember(version) { repo.knownBooks() }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var meNote by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { ctx.getSharedPreferences("ai_seen", 0).edit().putLong("tab", System.currentTimeMillis()).apply() }
    val shown = remember(books, all, known) {
        val noted = all.map { it.bookId }.toSet()
        books.filter { !it.hidden && !it.isComic && (it.id in known || it.id in noted || it.lastOpenedAt > 0) }
            .sortedWith(compareByDescending<io.github.galis228.materialereader.data.BookEntry> { it.id in known || it.id in noted }.thenByDescending { it.lastOpenedAt })
    }
    val me = all.filter { it.bookId == io.github.galis228.materialereader.ai.LibraryAi.ME }
    Scaffold(topBar = {
        TopAppBar(title = { Text("ИИ") }, actions = {
            if (busy) CircularProgressIndicator(Modifier.size(22.dp).padding(end = 4.dp), strokeWidth = 2.dp)
            IconButton(onClick = onModels) { Icon(Icons.Rounded.Memory, "Модели ИИ") }
        })
    }) { pad ->
        LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.primary)
                            Text("  Я как читатель", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        }
                        me.forEach { n -> Text(n.kind + " · " + dateFmt.format(java.util.Date(n.createdAt)), Modifier.fillMaxWidth().clickable { meNote = n.id }.padding(vertical = 6.dp), color = MaterialTheme.colorScheme.primary) }
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AssistChip(enabled = !busy, onClick = { busy = true; scope.launch { runCatching { io.github.galis228.materialereader.ai.LibraryAi.profile(ctx) }; busy = false } },
                                label = { Text("Мой профиль") }, leadingIcon = { Icon(Icons.Rounded.Person, null, Modifier.size(18.dp)) })
                            AssistChip(enabled = !busy, onClick = { busy = true; scope.launch { runCatching { io.github.galis228.materialereader.ai.LibraryAi.quotesByTopic(ctx) }; busy = false } },
                                label = { Text("Цитаты по темам") }, leadingIcon = { Icon(Icons.Rounded.FormatQuote, null, Modifier.size(18.dp)) })
                        }
                    }
                }
            }
            if (shown.isEmpty()) item(span = { androidx.compose.foundation.lazy.grid.GridItemSpan(maxLineSpan) }) {
                Text("Открой книгу — и здесь появится её ИИ-страница: персонажи, хронология, пересказы, справочник.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shown, key = { it.id }) { b ->
                val count = all.count { it.bookId == b.id }
                val pr = progress[b.id]
                Column(Modifier.clickableNoRipple { onBook(b.id) }) {
                    Box(Modifier.sharedTool("aibook-${b.id}")) {
                        BookCover(b, Modifier.fillMaxWidth().aspectRatio(0.68f))
                        if (count > 0) Badge(Modifier.align(Alignment.TopEnd).padding(6.dp), containerColor = MaterialTheme.colorScheme.primary) { Text("$count") }
                        if (pr?.running == true) androidx.compose.material3.LinearWavyProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(6.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(b.title, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(if (b.id in known) "ИИ читает с тобой" else "ещё не читал", style = MaterialTheme.typography.labelSmall,
                        color = if (b.id in known) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    all.firstOrNull { it.id == meNote }?.let { n ->
        XSheet(onDismissRequest = { meNote = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Box {
                Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(n.kind, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        NoteActions(n) { meNote = null }
                    }
                    NoteView(n) { onOpenAt(n.bookId, n.block) }
                }
            }
        }
    }
}

/** Plain-text preview of a Markdown answer, without the diagram blocks. */
internal fun preview(md: String): String = md.replace(Regex("```[\\s\\S]*?```"), " ")
    .replace(Regex("[#*_>|`-]+"), " ").replace(Regex("\\s+"), " ").trim().take(180)

@Composable
internal fun NoteView(n: AiNote, onGo: () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(listOfNotNull(n.query.takeIf { it.isNotEmpty() }, n.chapter.takeIf { it.isNotEmpty() }, dateFmt.format(java.util.Date(n.createdAt))).joinToString(" · "),
            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RichAnswer(n.answer)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (n.bookId != io.github.galis228.materialereader.ai.LibraryAi.ME) FilledTonalButton(onClick = onGo) { Icon(Icons.AutoMirrored.Rounded.MenuBook, null); Text("  К месту в книге") }
        }
    }
}

@Composable
internal fun NoteActions(n: AiNote, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val history = remember { AiHistory.get(ctx) }
    IconButton(onClick = { history.togglePin(n.id) }) {
        Icon(if (n.pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin, if (n.pinned) "Открепить" else "Закрепить",
            tint = if (n.pinned) MaterialTheme.colorScheme.primary else LocalContentColor.current)
    }
    IconButton(onClick = {
        ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, "${n.bookTitle} — ${n.kind}\n\n${n.answer}"), null))
    }) { Icon(Icons.Rounded.Share, "Поделиться") }
    IconButton(onClick = { history.remove(n.id); onDelete() }) { Icon(Icons.Rounded.Delete, "Удалить") }
}

@Composable
internal fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier =
    this.then(Modifier.clickable(onClick = onClick))


