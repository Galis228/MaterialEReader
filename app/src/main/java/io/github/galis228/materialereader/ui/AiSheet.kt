package io.github.galis228.materialereader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.ShortText
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiHistory
import io.github.galis228.materialereader.ai.AiNote
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.BookAi
import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.ai.visibleAnswer
import io.github.galis228.materialereader.parse.ParsedBook
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/** A tile of the reader's AI sheet; [tool] is the screen it opens. */
private class AiTileDef(val key: String, val tile: String, val hint: String, val icon: ImageVector, val tool: String)

private val PAGE_TILES = listOf(
    AiTileDef("explain", "Объяснить", "что здесь происходит", Icons.Rounded.Psychology, "page"),
    AiTileDef("simple", "Проще", "простым языком", Icons.AutoMirrored.Rounded.ShortText, "page"),
    AiTileDef("refs", "Отсылки", "имена, цитаты, реалии", Icons.Rounded.Link, "page"),
    AiTileDef("words", "Слова", "трудные и старые", Icons.Rounded.Translate, "page"),
)
private val BOOK_TILES = listOf(
    AiTileDef("recap", "Напомнить", "что было до этого", Icons.Rounded.History, "recap"),
    AiTileDef("map", "Персонажи", "кто есть кто и связи", Icons.Rounded.Groups, "map"),
    AiTileDef("time", "Хронология", "события по порядку", Icons.Rounded.Timeline, "time"),
    AiTileDef("ref", "Справочник", "места, понятия, вещи", Icons.Rounded.Book, "ref"),
    AiTileDef("places", "Места", "где всё происходит", Icons.Rounded.Map, "places"),
    AiTileDef("themes", "Темы", "сквозные образы", Icons.Rounded.Insights, "themes"),
)

/**
 * The AI sheet in the reader: the smart «Спросить о книге» field, tiles for this page and for the book so far
 * (each opens its tool), and a link to everything the AI knows about the book.
 * [preset] — a selected passage to explain right here; [ask] — a question to put into the field.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSheet(
    book: ParsedBook, block: Int, onOpenSettings: () -> Unit, preset: String? = null, ask: String? = null, recapNow: Boolean = false,
    bookId: String = "", chapterTitle: String = "",
    onTool: (tool: String, focus: String?) -> Unit = { _, _ -> }, onHub: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val ctx = LocalContext.current
    val ai = remember { Ai.get(ctx) }
    val level = remember { io.github.galis228.materialereader.data.SettingsRepo(ctx) }.settings.collectAsState(initial = null).value?.aiLevel ?: 1
    val helper = remember(book, level) { BookAi(ai, book, level) }
    val scope = rememberCoroutineScope()
    var label by remember { mutableStateOf("…") }
    var online by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf(ask.orEmpty()) }
    var title by remember { mutableStateOf<String?>(null) }
    var answer by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val busy = job?.isActive == true
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.85f).dp

    LaunchedEffect(Unit) { label = ai.label(); online = ai.online() }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }

    fun run(head: String, make: suspend () -> Flow<String>, query: String, kind: String) {
        job?.cancel()
        title = head; answer = ""; error = null; status = "Думаю…"
        job = scope.launch {
            try {
                make().collect { answer = visibleAnswer(it); if (answer.isNotEmpty()) status = null }
                if (bookId.isNotEmpty()) AiHistory.get(ctx).add(AiNote(System.currentTimeMillis(), bookId, book.title, kind, query, answer, block, chapterTitle, System.currentTimeMillis()))
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { error = e.message ?: "Ошибка модели" }
            status = null
        }
    }

    /** «Спросить о книге»: a name opens the character, a place or a term the reference; anything else gets an answer here. */
    fun submit() {
        val q = input.trim(); if (q.isEmpty()) return
        scope.launch {
            val short = q.split(' ').size <= 3
            val intel = if (bookId.isEmpty() || !short) null else runCatching { IntelRepo.get(ctx).snapshot(bookId) }.getOrNull()
            if (intel != null) {
                intel.person(q)?.let { onTool("map", it.name); return@launch }
                intel.place(q)?.let { onTool("places", it.name); return@launch }
                intel.entry(q)?.let { onTool("ref", it.name); return@launch }
            }
            run(q, { if (short && q.first().isUpperCase()) helper.whoIs(q, block) else helper.ask(q, block) }, q, "Вопрос")
        }
    }

    LaunchedEffect(preset) { if (preset != null) run("Объяснить", { helper.explain(preset, single = true) }, "", "Объяснить фрагмент") }
    LaunchedEffect(recapNow) { if (recapNow && preset == null) run("Что было до этого", { helper.recap(block) }, "", "Где я остановился?") }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxH).padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (title != null) IconButton(onClick = { job?.cancel(); title = null; answer = ""; status = null; error = null }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") }
                else Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(title ?: "ИИ-помощник", style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text("$label · ${if (online) "через интернет" else "на телефоне"} · без спойлеров", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = onOpenSettings) { Icon(Icons.Rounded.Settings, "Настройки ИИ") }
                FilledTonalIconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Закрыть") }
            }
            OutlinedTextField(
                value = input, onValueChange = { input = it }, singleLine = true,
                placeholder = { Text("Спросить о книге: кто, где, почему…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { submit() }),
                trailingIcon = { FilledIconButton(onClick = { submit() }, enabled = input.isNotBlank() && !busy) { Icon(Icons.AutoMirrored.Rounded.Send, "Спросить") } },
                shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth(),
            )
            if (title == null) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Эта страница", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TileRow(PAGE_TILES, 4) { t -> onTool("page", t.key) }
                    Text("Книга до этого места", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    BOOK_TILES.chunked(3).forEach { row -> TileRow(row, 3) { t -> onTool(t.tool, null) } }
                    if (bookId.isNotEmpty()) OutlinedButton(onClick = onHub, Modifier.fillMaxWidth()) { Icon(Icons.Rounded.AutoStories, null); Text("  Всё о книге: сюжет, похожие, ответы") }
                    if (bookId.isNotEmpty()) ReadAlong(bookId, block)
                }
            } else Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                status?.let {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(10.dp))
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                error?.let { msg -> Text(msg, color = MaterialTheme.colorScheme.error); TextButton(onClick = onOpenSettings) { Text("Открыть настройки ИИ") } }
                if (answer.isNotEmpty()) RichAnswer(answer)
                if (answer.isNotEmpty() && !busy && bookId.isNotEmpty())
                    Text("Сохранено на странице книги в разделе «ИИ»", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
            if (busy) TextButton(onClick = { job?.cancel() }, modifier = Modifier.align(Alignment.End)) {
                Icon(Icons.Rounded.Stop, null); Text(" Остановить", fontWeight = FontWeight.Medium)
            }
        }
    }
}

/** «ИИ читает со мной»: the AI works through the book chapter by chapter as you read, never past your place. */
@Composable
private fun ReadAlong(bookId: String, block: Int) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("ai_seen", 0) }
    var on by remember { mutableStateOf(prefs.getBoolean("auto_$bookId", false)) }
    Surface(onClick = {
        on = !on
        prefs.edit().putBoolean("auto_$bookId", on).apply()
        if (on) IntelRepo.get(ctx).update(bookId, block + 1)
    }, shape = RoundedCornerShape(16.dp), color = if (on) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Sync, null)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("ИИ читает со мной", style = MaterialTheme.typography.titleSmall)
                Text(if (on) "Дочитал главу — обновились персонажи, хронология и пересказ. Дальше твоего места — нет" else "ИИ будет разбирать книгу по ходу чтения",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(10.dp))
            Switch(on, null)
        }
    }
}

@Composable
private fun TileRow(tiles: List<AiTileDef>, per: Int, onClick: (AiTileDef) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { t ->
            Surface(onClick = { onClick(t) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(t.icon, null, tint = MaterialTheme.colorScheme.primary)
                    Text(t.tile, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    if (per <= 3) Text(t.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, minLines = 2)
                }
            }
        }
        repeat(per - tiles.size) { Spacer(Modifier.weight(1f)) }
    }
}
