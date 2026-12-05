@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import io.github.galis228.materialereader.ui.foldContains
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiHistory
import io.github.galis228.materialereader.ai.AiNote
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.ai.visibleAnswer
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.ui.BookCover
import io.github.galis228.materialereader.ui.RichAnswer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class Tile(val key: String, val title: String, val icon: ImageVector, val color: Color)
private val TILES = listOf(
    Tile("map", "Персонажи", Icons.Rounded.Groups, Color(0xFF6750A4)), Tile("time", "Хронология", Icons.Rounded.Timeline, Color(0xFF00796B)),
    Tile("recap", "Пересказы", Icons.Rounded.History, Color(0xFFB3261E)), Tile("ref", "Справочник", Icons.Rounded.MenuBook2, Color(0xFF8D5A00)),
    Tile("places", "Карта мест", Icons.Rounded.Map, Color(0xFF2E7D32)), Tile("themes", "Темы и мотивы", Icons.Rounded.Insights, Color(0xFFC2185B)),
    Tile("page", "Разбор страницы", Icons.Rounded.Psychology, Color(0xFF1E5AA8)), Tile("plot", "Сюжет одним экраном", Icons.Rounded.AutoStories, Color(0xFF3F51B5)),
    Tile("similar", "Похожие книги", Icons.Rounded.AutoAwesome, Color(0xFF5B6300)),
)
private val Icons.Rounded.MenuBook2: ImageVector get() = Icons.Rounded.Book

/**
 * A book's AI page: a welcome-back recap, tiles that grow into the tools, the smart «Спросить о книге» field
 * that doubles as a search over everything the AI knows, pinned things and earlier answers.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AiBookHub(bookId: String, onBack: () -> Unit, onOpenTool: (String, String?) -> Unit, onOpenAt: (Int) -> Unit, onModels: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { IntelRepo.get(ctx) }
    val bc = rememberBookCtx(bookId)
    val notes by remember { AiHistory.get(ctx) }.all.collectAsState()
    val mine = remember(notes, bookId) { notes.filter { it.bookId == bookId } }
    val progress by repo.progress.collectAsState()
    val pr = progress[bookId]
    val prefs = remember { ctx.getSharedPreferences("ai_seen", 0) }
    var q by rememberSaveable { mutableStateOf("") }
    var answer by remember { mutableStateOf<AiNote?>(null) }
    var asking by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var confirmForget by remember { mutableStateOf(false) }
    var spoilerAsk by remember { mutableStateOf(false) }
    var auto by remember { mutableStateOf(prefs.getBoolean("auto_$bookId", false)) }
    var cost by remember { mutableStateOf<Double?>(null) }
    var pick by remember { mutableStateOf<String?>(null) }
    var bookModelName by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(bookId, pick) { bookModelName = repo.bookModel(bookId)?.name }
    val focus = LocalFocusManager.current
    val look = rememberLook("hub")

    val entry = bc?.entry
    val behind = entry != null && bc.intel.readTo < entry.position + 1 && entry.position + 1 > (bc.intel.units.firstOrNull()?.start ?: 0)
    LaunchedEffect(bookId, entry?.position, bc?.intel?.readTo) {
        if (entry != null && behind) cost = runCatching { repo.estimate(bookId, entry.position + 1) }.getOrNull()
        // reading along with you: catch up quietly when that's switched on
        if (entry != null && behind && auto && pr?.running != true) repo.update(bookId, entry.position + 1)
    }

    fun ask(text: String) {
        val b = bc ?: return
        val t = text.trim(); if (t.isEmpty()) return
        // a name opens the character, a place or term opens the reference — no AI needed
        b.intel.person(t)?.takeIf { t.split(' ').size <= 3 }?.let { onOpenTool("map", it.name); return }
        b.intel.place(t)?.takeIf { t.split(' ').size <= 3 }?.let { onOpenTool("places", it.name); return }
        b.intel.entry(t)?.takeIf { t.split(' ').size <= 3 }?.let { onOpenTool("ref", it.name); return }
        focus.clearFocus(); asking = true
        scope.launch {
            try {
                val ai = Ai.get(ctx)
                val budget = ai.budgetFor(AiTask.ASK)
                val book = Library.get(ctx).open(bookId)
                val pos = b.entry.position.coerceIn(0, maxOf(0, book.blocks.size - 1))
                val recent = withContext(Dispatchers.Default) {
                    val sb = StringBuilder(); var i = pos
                    while (i >= 0 && sb.length < budget / 2) { sb.insert(0, book.blocks[i].text + "\n"); i-- }
                    sb.takeLast(budget / 2).toString()
                }
                val known = buildString {
                    b.intel.recaps.values.sortedBy { it.unit }.forEach { append("- ").append(b.intel.units.getOrNull(it.unit)?.title).append(": ").append(it.line).append('\n') }
                    b.intel.people.values.filter { !it.minor }.sortedByDescending { it.mentions }.take(25).forEach { append("* ").append(it.name).append(" — ").append(it.about).append('\n') }
                }.take(budget / 2)
                val sys = "Ты помощник читателя книги «${b.entry.title}». Отвечай по-русски, коротко, в Markdown. Только по прочитанному: ни слова о том, что будет дальше. Если ответ дальше по книге — скажи, что это ещё впереди."
                val id = System.currentTimeMillis()
                // every chunk is the whole answer so far, not a piece to append
                ai.streamFor(AiTask.ASK, sys, "Вопрос: $t\n\nКратко о прочитанном:\n$known\n\nПоследние страницы:\n$recent", maxOut = 700).collect {
                    answer = AiNote(id, bookId, b.entry.title, "Вопрос", t, visibleAnswer(it), pos, b.intel.unitOf(pos)?.title ?: "", id)
                }
                answer?.let { AiHistory.get(ctx).add(it) }
                q = ""
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { toast(ctx, e.message ?: "Ошибка ИИ") }
            asking = false
        }
    }

    Surface(Modifier.fillMaxSize().sharedTool("aibook-$bookId"), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
            TopAppBar(
                title = { Text(entry?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
                actions = {
                    LookButton("hub", bookId)
                    IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, "Ещё") }
                    DropdownMenu(menu, { menu = false }) {
                        LocalOpenLooks.current?.let { openLooks -> DropdownMenuItem(text = { Text("Вид ИИ-разбора") }, leadingIcon = { Icon(Icons.Rounded.Palette, null) }, onClick = { menu = false; openLooks(bookId) }) }
                        DropdownMenuItem(text = { Text("Модели ИИ") }, leadingIcon = { Icon(Icons.Rounded.Memory, null) }, onClick = { menu = false; onModels() })
                        DropdownMenuItem(text = { Text("ИИ читает со мной") }, leadingIcon = { Icon(Icons.Rounded.Sync, null) },
                            trailingIcon = { Switch(auto, null) }, onClick = { auto = !auto; prefs.edit().putBoolean("auto_$bookId", auto).apply() })
                        DropdownMenuItem(text = { Text("Перечитать начисто…") }, leadingIcon = { Icon(Icons.Rounded.Refresh, null) }, onClick = { menu = false; pick = "reread" })
                        DropdownMenuItem(text = { Text("Забыть всё о книге") }, leadingIcon = { Icon(Icons.Rounded.DeleteSweep, null) }, onClick = { menu = false; confirmForget = true })
                    }
                },
            )
            if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@Column }
            val intel = bc.intel
            LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item(key = "head") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookCover(bc.entry, Modifier.width(64.dp).height(94.dp), corner = 10.dp, titleSize = 8)
                        Column(Modifier.padding(start = 14.dp).weight(1f)) {
                            Text(bc.entry.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text("Прочитано ${(bc.entry.progress * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                            Text(if (intel.isEmpty) "ИИ ещё не читал эту книгу" else "ИИ знает до: ${intel.units.lastOrNull { it.doneTo > it.start }?.title ?: "—"}",
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            val shown = remember(bookId, bc.hidden) { spoilersShown(ctx, bookId) }
                            if (bc.hidden) Text("ИИ прочитал дальше тебя — это скрыто", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (bc.hidden || shown) TextButton(onClick = { spoilerAsk = true }, contentPadding = PaddingValues(0.dp)) {
                                Text(if (shown) "Скрыть то, что дальше моего места" else "Показать всё, что прочитал ИИ")
                            }
                        }
                    }
                }
                if (bc.entry.series.isNotBlank()) item(key = "series") { SeriesCard(bookId, bc) }
                item(key = "sync") {
                    // a trial: only the first part read, the reader is further on — show what came out and what it cost
                    val firstEnd = intel.units.firstOrNull()?.end ?: 0
                    val trial = !intel.isEmpty && intel.readTo <= firstEnd && bc.entry.position + 1 > firstEnd && pr?.running != true
                    AnimatedVisibility(behind || pr?.running == true || pr?.error != null, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                            Column(Modifier.padding(14.dp)) {
                                if (pr?.running == true) {
                                    Text(pr.paused ?: "ИИ читает: ${pr.done} из ${pr.total} частей", fontWeight = FontWeight.SemiBold)
                                    androidx.compose.material3.LinearWavyProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.fillMaxWidth().padding(vertical = 8.dp))
                                    TextButton(onClick = { repo.cancel(bookId) }) { Text("Остановить") }
                                } else if (trial) {
                                    Text("Первая глава прочитана", fontWeight = FontWeight.SemiBold)
                                    Text("${intel.people.values.count { !it.minor }} персонажей · ${intel.visibleEvents().size} событий · ${intel.places.size} мест · ${intel.entries.size} статей",
                                        style = MaterialTheme.typography.bodyMedium)
                                    Text("Модель: ${intel.model.ifBlank { "—" }} · стоило ${if (intel.spent == 0.0) "0 (на телефоне)" else money(intel.spent)}", style = MaterialTheme.typography.labelMedium)
                                    Text("Загляни в плитки ниже. Нравится — читай дальше; нет — попробуй другой моделью.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { repo.update(bookId, bc.entry.position + 1) }) { Text("Дальше до моего места") }
                                        OutlinedButton(onClick = { pick = "trial" }) { Text("Другой моделью") }
                                    }
                                    cost?.let { Text(if (it == 0.0) "Дальше — бесплатно, на телефоне" else "Дальше ≈ ${money(it)}", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall) }
                                } else {
                                    pr?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                                    Text(if (intel.isEmpty) "Пусть ИИ прочитает книгу до твоего места — появятся персонажи, хронология, пересказы и справочник." else "Ты ушёл вперёд — ИИ догонит за минуту.", style = MaterialTheme.typography.bodyMedium)
                                    if (intel.isEmpty) {
                                        Text("Не уверен в модели? Сначала попробуй на одной главе — увидишь, что получится и сколько стоит.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Button(onClick = { scope.launch { repo.update(bookId, repo.firstPartEnd(bookId)) } }) { Text("Попробовать на главе") }
                                            OutlinedButton(onClick = { repo.update(bookId, bc.entry.position + 1) }) { Text("Сразу до места") }
                                        }
                                        TextButton(onClick = { pick = "first" }) { Text("Чем читать: " + (bookModelName ?: "как в «Модели ИИ»")) }
                                    } else Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Button(onClick = { repo.update(bookId, bc.entry.position + 1) }) { Text("Догнать") }
                                        Text("  " + (cost?.let { if (it == 0.0) "бесплатно, на телефоне" else "≈ ${money(it)}" } ?: ""), style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }
                }
                item(key = "ask") {
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), singleLine = true,
                        placeholder = { Text("Спросить о книге или найти") }, leadingIcon = { Icon(Icons.Rounded.AutoAwesome, null) },
                        trailingIcon = { if (asking) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp) else if (q.isNotBlank()) IconButton(onClick = { ask(q) }) { Icon(Icons.AutoMirrored.Rounded.Send, "Спросить") } },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send), keyboardActions = KeyboardActions(onSend = { ask(q) }))
                    if (q.isBlank()) Text("Имя откроет персонажа, место или слово — справочник, остальное ответит ИИ без спойлеров.",
                        Modifier.padding(start = 16.dp, top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (q.trim().length >= 2) item(key = "found") { SearchResults(intel, q.trim(), onOpenTool, onOpenAt) }
                else {
                    val last = intel.units.indexOfLast { it.doneTo > it.start }
                    val seen = prefs.getInt("recap_$bookId", -1)
                    if (last >= 0 && seen < last) intel.recaps[last]?.let { r ->
                        item(key = "welcome") {
                            Surface(onClick = { onOpenTool("recap", null) }, shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                                Column(Modifier.padding(16.dp)) {
                                    Text(if (seen < 0) "Где ты остановился" else "С возвращением! Напомню, что было", style = MaterialTheme.typography.labelLarge)
                                    Text(r.line, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleMedium)
                                    if (r.open.isNotBlank()) Text("Вопрос: " + r.open, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
                                    Text("Подробнее →", Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                    item(key = "tiles") { HubTools(look, intel, onOpenTool) }
                    val pins = intel.visibleEvents().filter { it.pinned }
                    val pinnedNotes = mine.filter { it.pinned }
                    if (pins.isNotEmpty() || pinnedNotes.isNotEmpty()) item(key = "pins") {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("★ Закреплённое", style = MaterialTheme.typography.titleSmall)
                            pins.forEach { e -> ListItem(headlineContent = { Text(e.title) }, supportingContent = { Text(intel.units.getOrNull(e.unit)?.title ?: "") },
                                leadingContent = { Icon(EVENT_KINDS[e.type]?.third ?: Icons.Rounded.Star, null) }, modifier = Modifier.clickable { onOpenTool("time", e.title) }) }
                            pinnedNotes.forEach { n -> ListItem(headlineContent = { Text(n.query.ifEmpty { n.kind }, maxLines = 1) }, supportingContent = { Text(io.github.galis228.materialereader.ui.preview(n.answer), maxLines = 2) },
                                leadingContent = { Icon(Icons.Rounded.PushPin, null) }, modifier = Modifier.clickable { answer = n }) }
                        }
                    }
                    val qa = mine.filter { !it.pinned }.take(8)
                    if (qa.isNotEmpty()) item(key = "recent") {
                        Column {
                            Text("Недавние ответы", style = MaterialTheme.typography.titleSmall)
                            qa.forEach { n ->
                                ListItem(headlineContent = { Text(n.query.ifEmpty { n.kind }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    supportingContent = { Text(io.github.galis228.materialereader.ui.preview(n.answer), maxLines = 2, overflow = TextOverflow.Ellipsis) },
                                    overlineContent = { Text(n.kind) }, modifier = Modifier.clickable { answer = n })
                            }
                        }
                    }
                }
            }
        }
    }
    answer?.let { n -> AnswerSheet(n, bc?.intel, streaming = asking, onOpenTool = { k, f -> answer = null; onOpenTool(k, f) }, onOpenAt = { answer = null; onOpenAt(it) }) { answer = null } }
    pick?.let { why ->
        ModelPickDialog(
            title = when (why) { "reread" -> "Перечитать начисто"; "trial" -> "Попробовать другой моделью"; else -> "Чем читать эту книгу" },
            text = when (why) {
                "reread" -> "ИИ забудет найденное и прочитает книгу до твоего места заново. Твои исправления, заметки и свои события останутся."
                "trial" -> "Первая глава будет прочитана заново выбранной моделью — сравни результат."
                else -> "Модель для всех задач этой книги. Остальные книги — как в «Модели ИИ»."
            },
            onDismiss = { pick = null },
        ) { m ->
            pick = null
            scope.launch {
                when (why) {
                    "reread" -> repo.reread(bookId, m, (bc?.entry?.position ?: 0) + 1)
                    "trial" -> repo.reread(bookId, m, repo.firstPartEnd(bookId).takeIf { it > 0 } ?: ((bc?.entry?.position ?: 0) + 1))
                    else -> { repo.setBookModel(bookId, m); bookModelName = m?.name }
                }
            }
        }
    }
    if (spoilerAsk) {
        val shown = spoilersShown(ctx, bookId)
        AlertDialog(onDismissRequest = { spoilerAsk = false },
            title = { Text(if (shown) "Скрыть дальнейшее?" else "Показать спойлеры?") },
            text = { Text(if (shown) "Экраны ИИ снова покажут только то, что ты уже прочитал." else "Персонажи, события и пересказы откроются до места, которое прочитал ИИ, — дальше твоего. Это спойлеры.") },
            confirmButton = { TextButton(onClick = { setSpoilersShown(ctx, bookId, !shown); spoilerAsk = false; IntelRepo.get(ctx).touch() }) { Text(if (shown) "Скрыть" else "Показать") } },
            dismissButton = { TextButton(onClick = { spoilerAsk = false }) { Text("Отмена") } })
    }
    if (confirmForget) AlertDialog(onDismissRequest = { confirmForget = false }, title = { Text("Забыть всё о книге?") },
        text = { Text("Персонажи, хронология, пересказы, справочник и ответы ИИ по этой книге удалятся. Твои заметки к тексту останутся.") },
        confirmButton = { TextButton(onClick = { repo.forget(bookId); AiHistory.get(ctx).removeBook(bookId); confirmForget = false }) { Text("Забыть") } },
        dismissButton = { TextButton(onClick = { confirmForget = false }) { Text("Отмена") } })
}

/** The tools of the hub in a look: «Плитки», «Список» (rows with a live hint) or «Журнал» (the latest part big, the rest in a strip). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HubTools(look: Int, intel: Intel, onOpenTool: (String, String?) -> Unit) {
    when (look) {
        1 -> Column {
            TILES.forEachIndexed { i, t ->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { onOpenTool(t.key, null) }.padding(vertical = 10.dp, horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(t.color.copy(alpha = .16f)), Alignment.Center) { Icon(t.icon, null, tint = t.color) }
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text(t.title, fontWeight = FontWeight.SemiBold)
                        Text(preview(intel, t.key), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    when (t.key) {
                        "map" -> Row { intel.people.values.filter { !it.minor }.sortedByDescending { it.mentions }.take(3).forEachIndexed { k, p -> Box(Modifier.offset(x = (-8 * k).dp)) { Avatar(p.name, groupColor(p.group), 28) } } }
                        "themes" -> androidx.compose.foundation.Canvas(Modifier.size(56.dp, 26.dp)) {
                            val v = intel.themes.values.maxByOrNull { it.weight.values.sum() }?.weight ?: emptyMap()
                            val n = (v.keys.maxOrNull() ?: 0) + 1
                            val path = androidx.compose.ui.graphics.Path()
                            (0 until n).forEach { u -> val x = if (n <= 1) 0f else size.width * u / (n - 1); val y = size.height * (1f - (v[u] ?: 0) / 3f); if (u == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                            drawPath(path, t.color, style = androidx.compose.ui.graphics.drawscope.Stroke(2.5.dp.toPx()))
                        }
                        else -> Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (i < TILES.size - 1) HorizontalDivider(color = MaterialTheme.colorScheme.surfaceContainerHighest)
            }
        }
        2 -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val last = intel.units.indexOfLast { it.doneTo > it.start }
            val r = intel.recaps[last]
            Surface(onClick = { onOpenTool("recap", null) }, shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(20.dp)) {
                    Text(("Где ты сейчас · " + (intel.units.getOrNull(last)?.title ?: "")).uppercase(), style = MaterialTheme.typography.labelSmall, letterSpacing = 1.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r?.line ?: "Пусть ИИ прочитает книгу — здесь появится главное о прочитанном", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineSmall, fontFamily = androidx.compose.ui.text.font.FontFamily.Serif)
                    r?.open?.takeIf { it.isNotBlank() }?.let { Text("Открытый вопрос: $it", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium) }
                }
            }
            val people = intel.people.values.filter { !it.minor && !it.cameo }.sortedByDescending { it.mentions }.take(10)
            if (people.isNotEmpty()) {
                Text("ЛЮДИ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(people, key = { it.name }) { p ->
                        Column(Modifier.width(62.dp).clip(RoundedCornerShape(12.dp)).clickable { onOpenTool("map", p.name) }, horizontalAlignment = Alignment.CenterHorizontally) {
                            Avatar(p.name, groupColor(p.group), 50)
                            Text(p.name.substringBefore(' '), style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            Text("ВСЁ О КНИГЕ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(TILES.filter { it.key != "map" }, key = { it.key }) { t ->
                    Surface(onClick = { onOpenTool(t.key, null) }, shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.size(150.dp, 124.dp)) {
                        Column(Modifier.padding(14.dp)) {
                            Icon(t.icon, null, tint = t.color)
                            Spacer(Modifier.weight(1f))
                            Text(t.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(preview(intel, t.key), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        else -> FlowRow(maxItemsInEachRow = 2, horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TILES.forEach { t -> ToolTile(t, preview(intel, t.key), Modifier.weight(1f)) { onOpenTool(t.key, null) } }
        }
    }
}

/**
 * The series this book belongs to: its place in it, «Эта книга / Вся серия» for the AI screens,
 * what happened in the earlier volumes and the way to change the order.
 */
@Composable
private fun SeriesCard(bookId: String, bc: BookCtx) {
    val ctx = LocalContext.current
    val repo = remember { IntelRepo.get(ctx) }
    val lib = remember { Library.get(ctx) }
    val books by lib.books.collectAsState()
    val order = remember(books, bc.entry.series) { lib.seriesBooks(bc.entry.series) }
    val at = order.indexOfFirst { it.id == bookId }
    val before = order.take(at.coerceAtLeast(0))
    val read = remember(books, bookId, bc.intel) { repo.previousVolumes(bookId).toSet() }
    var whole by remember(bookId) { mutableStateOf(repo.wholeSeries(bookId)) }
    var edit by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CollectionsBookmark, null, tint = MaterialTheme.colorScheme.primary)
                Column(Modifier.weight(1f).padding(start = 10.dp)) {
                    Text("Серия «${bc.entry.series}»", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Том ${at + 1} из ${order.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                TextButton(onClick = { edit = true }) { Text("Порядок") }
            }
            if (before.isNotEmpty()) {
                if (!repo.seriesMemory) Text("Память серии выключена в «Модели ИИ».", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall)
                else {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                        SegmentedButton(!whole, { whole = false; repo.setWholeSeries(bookId, false) }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Эта книга") }
                        SegmentedButton(whole, { whole = true; repo.setWholeSeries(bookId, true) }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Вся серия") }
                    }
                    Text(if (whole) "Персонажи, связи, места, справочник и важные события прошлых томов видны на всех экранах." else "Экраны показывают только эту книгу.",
                        Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val unread = before.filter { it.id !in read }
                    if (unread.isNotEmpty()) Text("ИИ ещё не читал: " + unread.joinToString { "«${it.title}»" } + ". Открой их разбор — и он запомнит и их.",
                        Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                    if (whole && bc.intel.past.isNotEmpty()) {
                        TextButton(onClick = { open = !open }, contentPadding = PaddingValues(0.dp)) {
                            Text(if (open) "Скрыть прошлые тома" else "Что было в прошлых томах"); Icon(if (open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null)
                        }
                        androidx.compose.animation.AnimatedVisibility(open) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                bc.intel.past.forEach { v ->
                                    Column {
                                        Text(v.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                        Text("${v.people} персонажей · ${v.events} событий", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        v.recaps.forEach { (part, line) -> Text("• " + (if (part.isNotBlank()) "$part: " else "") + line, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodySmall) }
                                        if (v.recaps.isEmpty()) Text("Пересказов нет", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }
            } else if (order.size > 1) Text("Это первый том: ИИ запомнит его для следующих.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    if (edit) io.github.galis228.materialereader.ui.SeriesEditorSheet(listOf(bookId)) { edit = false }
}

/** The hub drawn small for the look previews. */
@Composable
internal fun HubLookPreview(look: Int, bc: BookCtx) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(bc.entry.title, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(bc.entry.author, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        HubTools(look, bc.intel) { _, _ -> }
    }
}

private fun preview(i: Intel, key: String): String = when (key) {
    "map" -> i.people.values.filter { !it.minor }.sortedByDescending { it.mentions }.take(3).joinToString { it.name.substringBefore(' ') }.ifEmpty { "кто есть кто" }
    "time" -> i.visibleEvents().maxByOrNull { it.unit * 1000 + it.imp }?.title ?: "события по порядку"
    "recap" -> i.recaps.maxByOrNull { it.key }?.value?.line ?: "главы и куски"
    "ref" -> if (i.entries.isEmpty()) "места, понятия, слова" else "${i.entries.size} статей"
    "places" -> if (i.places.isEmpty()) "где всё происходит" else i.places.values.take(3).joinToString { it.name }
    "themes" -> i.themes.values.sortedByDescending { it.weight.values.sum() }.take(2).joinToString { it.name }.ifEmpty { "сквозные образы" }
    "page" -> "объяснить, проще, отсылки"
    "plot" -> "постер книги"
    else -> "что читать дальше"
}

@Composable
private fun ToolTile(t: Tile, sub: String, modifier: Modifier, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = t.color.copy(alpha = .12f), modifier = modifier.height(108.dp).sharedTool("tool-${t.key}")) {
        Column(Modifier.padding(14.dp)) {
            Icon(t.icon, null, tint = t.color)
            Spacer(Modifier.weight(1f))
            Text(t.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(minFontSize = 14.sp, maxFontSize = LocalTextStyle.current.fontSize))
            Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Everything the AI knows that matches, grouped: characters, reference, events, places, themes, recaps. */
@Composable
private fun SearchResults(intel: Intel, q: String, onOpenTool: (String, String?) -> Unit, onOpenAt: (Int) -> Unit) {
    val groups = remember(intel, q) {
        fun has(vararg s: String) = s.any { foldContains(it, q) }
        listOf(
            Triple("Персонажи", "map", intel.people.values.filter { p -> has(p.name, p.about, *p.aliases.toTypedArray()) }.sortedByDescending { it.mentions }.take(6).map { it.name to it.about }),
            Triple("Справочник", "ref", intel.entries.values.filter { e -> has(e.name, e.def, *e.aliases.toTypedArray()) }.take(6).map { it.name to it.def }),
            Triple("События", "time", intel.visibleEvents().filter { e -> has(e.title, e.text, *e.people.toTypedArray()) }.take(6).map { it.title to (intel.units.getOrNull(it.unit)?.title ?: "") }),
            Triple("Места", "places", intel.places.values.filter { has(it.name, it.about) }.take(4).map { it.name to it.about }),
            Triple("Темы", "themes", intel.themes.values.filter { has(it.name, it.desc) }.take(4).map { it.name to it.desc }),
            Triple("Пересказы", "recap", intel.recaps.values.filter { has(it.line, it.details) }.sortedBy { it.unit }.take(4).map { (intel.units.getOrNull(it.unit)?.title ?: "") to it.line }),
        ).filter { it.third.isNotEmpty() }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (groups.isEmpty()) Text("В прочитанном не найдено. Нажми ➤ — спрошу ИИ.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        groups.forEach { (title, tool, rows) ->
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            rows.forEach { (h, s) ->
                ListItem(headlineContent = { Text(h, maxLines = 1, overflow = TextOverflow.Ellipsis) }, supportingContent = { Text(s, maxLines = 2, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.clickable { onOpenTool(tool, if (tool == "recap" || tool == "themes") null else h) })
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnswerSheet(n: AiNote, intel: Intel?, streaming: Boolean, onOpenTool: (String, String?) -> Unit, onOpenAt: (Int) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    CloseableSheet(onDismiss) {
        Text(n.query.ifEmpty { n.kind }, Modifier.padding(end = 0.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(listOf(n.kind, n.chapter).filter { it.isNotBlank() }.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()).padding(top = 8.dp)) { RichAnswer(n.answer) }
        if (streaming) androidx.compose.material3.LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        else if (intel != null) {
            // links: everyone and everything from the answer that the AI knows about
            val people = intel.people.values.filter { p -> (listOf(p.name) + p.aliases).any { it.length > 2 && n.answer.contains(it) } }.take(6)
            val terms = intel.entries.values.filter { it.name.length > 2 && n.answer.contains(it.name, true) }.take(6)
            if (people.isNotEmpty() || terms.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                people.forEach { p -> AssistChip(onClick = { onOpenTool("map", p.name) }, label = { Text(p.name) }, leadingIcon = { Avatar(p.name, groupColor(p.group), 20) }) }
                terms.forEach { e -> SuggestionChip(onClick = { onOpenTool("ref", e.name) }, label = { Text(e.name) }) }
            }
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onOpenAt(n.block) }) { Text("К месту в книге") }
                val pinned = remember(n.id) { mutableStateOf(n.pinned) }
                OutlinedButton(onClick = { AiHistory.get(ctx).togglePin(n.id); pinned.value = !pinned.value }) { Icon(Icons.Rounded.PushPin, null, Modifier.size(18.dp)); Text(if (pinned.value) " Открепить" else " Закрепить") }
                IconButton(onClick = { AiHistory.get(ctx).remove(n.id); onDismiss() }) { Icon(Icons.Rounded.Delete, "Удалить") }
            }
        }
    }
}

/** Picks a model for one book: any of the phone's models or the cloud ones, or «как в Модели ИИ» (null). */
@Composable
private fun ModelPickDialog(title: String, text: String, onDismiss: () -> Unit, onPick: (io.github.galis228.materialereader.ai.ModelRef?) -> Unit) {
    val ctx = LocalContext.current
    val choices by produceState(emptyList<io.github.galis228.materialereader.ai.ModelRef>()) { value = Ai.get(ctx).choices() }
    AlertDialog(onDismissRequest = onDismiss, title = { Text(title) }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            ListItem(headlineContent = { Text("Как в «Модели ИИ»") }, supportingContent = { Text("своя модель для каждой задачи") }, modifier = Modifier.clickable { onPick(null) })
            choices.filter { !it.isAuto }.forEach { m ->
                val price = if (m.isLocal) "бесплатно, на телефоне" else IntelRepo.price(m.id.substringAfter(':')).let { (i, o) -> "облако · $$i / $$o за 1 млн токенов" }
                ListItem(headlineContent = { Text(m.name) }, supportingContent = { Text(price) },
                    leadingContent = { Icon(if (m.isLocal) Icons.Rounded.PhoneAndroid else Icons.Rounded.Cloud, null) }, modifier = Modifier.clickable { onPick(m) })
            }
        }
    }, confirmButton = { TextButton(onClick = onDismiss) { Text("Отмена") } })
}
