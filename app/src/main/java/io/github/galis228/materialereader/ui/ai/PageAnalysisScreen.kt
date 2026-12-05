@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.visibleAnswer
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.ui.RichAnswer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val MODES = listOf("explain" to "Объяснить", "simple" to "Проще", "refs" to "Отсылки", "words" to "Слова")

/** The page under a magnifier: explain it, retell it simply, its allusions, its hard words; long-press a sentence for just that one. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageAnalysisScreen(bookId: String, from: Int, to: Int, mode0: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val ai = remember { Ai.get(ctx) }
    val entry = remember(bookId) { Library.get(ctx).entry(bookId) }
    val text by produceState<String?>(null, bookId, from, to) {
        value = runCatching {
            val bl = Library.get(ctx).open(bookId).blocks
            val a = from.coerceIn(0, bl.size); bl.subList(a, minOf(maxOf(to, a + 1), bl.size)).joinToString("\n") { it.text }
        }.getOrDefault("")
    }
    var mode by rememberSaveable { mutableStateOf(mode0?.takeIf { m -> MODES.any { it.first == m } } ?: "explain") }
    var deep by rememberSaveable { mutableStateOf(false) }
    var showText by rememberSaveable { mutableStateOf(false) }
    val answers = remember { mutableStateMapOf<String, String>() }
    var busy by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    var sentence by remember { mutableStateOf<String?>(null) }
    val sys = "Ты — помощник читателя книги «${entry?.title ?: ""}». Отвечай по-русски, в Markdown, без спойлеров: опирайся только на данный текст."
    fun prompt(m: String, t: String, d: Boolean) = when (m) {
        "explain" -> (if (d) "Подробно разбери" else "Коротко, в 3–5 предложениях, объясни") + ", что происходит в этом фрагменте и почему это важно.\n\n$t"
        "simple" -> "Перескажи этот фрагмент простым современным языком, близко к тексту, ничего не добавляя.\n\n$t"
        "refs" -> "Найди в этом фрагменте отсылки: исторические лица и события, цитаты, мифы, реалии эпохи. Каждую поясни одной-двумя фразами. Если отсылок нет — так и скажи.\n\n$t"
        else -> "Выпиши трудные, устаревшие и редкие слова из этого фрагмента: **слово** — значение в этом контексте. Не больше ${if (d) 20 else 10}.\n\n$t"
    }
    fun run(m: String, d: Boolean) {
        val t = text ?: return
        val key = "$m/$d"
        if (answers[key] != null) return
        job?.cancel(); error = null; busy = key
        job = scope.launch {
            try {
                val task = if (m == "words") AiTask.WORDS else AiTask.PAGE
                ai.streamFor(task, sys, prompt(m, t.take(ai.budgetFor(task)), d), maxOut = if (d) 1100 else 600).collect { answers[key] = visibleAnswer(it) }
            } catch (e: CancellationException) { answers.remove(key); throw e }
            catch (e: Exception) { error = e.message ?: "Ошибка"; answers.remove(key) }
            finally { if (busy == key) busy = null }
        }
    }
    val look = rememberLook("page")
    LaunchedEffect(text, mode, deep, look) { if (text != null) run(if (look > 0) "words" else mode, deep) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    ToolScaffold("Разбор страницы", entry?.title ?: "", "tool-page", onBack, actions = {
        LookButton("page", bookId)
        IconButton(onClick = { showText = !showText }) { Icon(if (showText) Icons.Rounded.VisibilityOff else Icons.AutoMirrored.Rounded.Notes, "Текст страницы") }
    }) {
        if (look > 0) {
            Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow {
                    SegmentedButton(!deep, { deep = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Главные слова") }
                    SegmentedButton(deep, { deep = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Больше") }
                }
                Spacer(Modifier.weight(1f))
                if (busy != null) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp)) }
            val t = text
            if (t == null) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }
            else Box(Modifier.weight(1f)) { PageLookBody(look, t, answers["words/$deep"].orEmpty()) { sentence = it } }
            sentence?.let { st -> SentenceSheet(st, sys) { sentence = null } }
            return@ToolScaffold
        }
        PrimaryTabRow(selectedTabIndex = MODES.indexOfFirst { it.first == mode }) {
            MODES.forEach { (k, l) -> Tab(mode == k, { mode = k }, text = { Text(l) }) }
        }
        Row(Modifier.padding(16.dp, 8.dp), verticalAlignment = Alignment.CenterVertically) {
            SingleChoiceSegmentedButtonRow {
                SegmentedButton(!deep, { deep = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Кратко") }
                SegmentedButton(deep, { deep = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Подробно") }
            }
            Spacer(Modifier.weight(1f))
            if (busy != null) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); TextButton(onClick = { job?.cancel(); busy = null }) { Text("Стоп") } }
            else IconButton(onClick = { answers.remove("$mode/$deep"); run(mode, deep) }) { Icon(Icons.Rounded.Refresh, "Заново") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            if (showText) text?.let { t ->
                Text("Долгое нажатие на предложение — разобрать только его", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.padding(vertical = 8.dp)) {
                    Column(Modifier.padding(12.dp)) {
                        remember(t) { t.split(Regex("(?<=[.!?…])\\s+")).filter { it.isNotBlank() } }.forEach { s ->
                            Text(s, Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                                .then(if (s == sentence) Modifier.background(MaterialTheme.colorScheme.primaryContainer) else Modifier)
                                .combinedClickable(onClick = {}, onLongClick = { sentence = s }).padding(2.dp), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
            AnimatedContent("$mode/$deep", transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "page") { key ->
                val a = answers[key]
                if (a.isNullOrBlank()) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { if (text == null || busy == key) androidx.compose.material3.LoadingIndicator() }
                else RichAnswer(a, Modifier.padding(bottom = 24.dp))
            }
        }
    }
    sentence?.let { s -> SentenceSheet(s, sys) { sentence = null } }
}

/** «**слово** — значение» lines of the words answer. */
internal fun parseWords(a: String): List<Pair<String, String>> =
    Regex("""\*\*(.+?)\*\*\s*[—–-]+\s*(.+)""").findAll(a).map { it.groupValues[1].trim() to it.groupValues[2].trim().trimEnd('.') }.filter { it.first.length >= 2 }.toList()

/**
 * The page with its hard words explained in a look: «Поля» (notes on the margin next to the sentence)
 * or «Подсказки» (the words underlined in the text, a tap shows the meaning).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PageLookBody(look: Int, text: String, answer: String, onSentence: (String) -> Unit) {
    val words = remember(answer) { parseWords(answer) }
    val sentences = remember(text) { text.split(Regex("(?<=[.!?…])\\s+")).filter { it.isNotBlank() } }
    fun found(s: String) = words.filter { (w, _) -> s.contains(w, true) || s.contains(w.take(maxOf(4, w.length - 2)), true) }
    val mark = MaterialTheme.colorScheme.tertiary
    val serif = androidx.compose.ui.text.font.FontFamily.Serif
    fun styled(s: String, ws: List<Pair<String, String>>, onWord: ((Pair<String, String>) -> Unit)?) = androidx.compose.ui.text.buildAnnotatedString {
        append(s)
        ws.forEach { p ->
            val stem = p.first.take(maxOf(4, p.first.length - 2))
            val i = s.indexOf(p.first, ignoreCase = true).takeIf { it >= 0 } ?: s.indexOf(stem, ignoreCase = true)
            if (i < 0) return@forEach
            var e = i + stem.length; while (e < s.length && s[e].isLetter()) e++
            val style = androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline, color = mark)
            if (onWord != null) addLink(androidx.compose.ui.text.LinkAnnotation.Clickable(p.first, androidx.compose.ui.text.TextLinkStyles(style)) { onWord(p) }, i, e)
            else addStyle(style, i, e)
        }
    }
    if (look == 1) LazyColumnPage {
        sentences.forEach { s ->
            val ws = found(s)
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(styled(s, ws, null), Modifier.weight(.62f).combinedClickable(onClick = {}, onLongClick = { onSentence(s) }), fontFamily = serif, style = MaterialTheme.typography.bodyMedium)
                Column(Modifier.weight(.38f).padding(start = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    ws.forEach { (w, m) ->
                        Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.tertiaryContainer, contentColor = MaterialTheme.colorScheme.onTertiaryContainer) {
                            Text(androidx.compose.ui.text.buildAnnotatedString { pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)); append(w); pop(); append(" — "); append(m) },
                                Modifier.padding(6.dp), style = MaterialTheme.typography.labelSmall, fontStyle = androidx.compose.ui.text.font.FontStyle.Italic)
                        }
                    }
                }
            }
        }
        if (answer.isBlank()) Text("ИИ ищет трудные слова…", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("Пояснения на полях — рядом со своей строкой. Долгое нажатие на предложение — разобрать его.", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        var tip by remember { mutableStateOf<Pair<String, String>?>(null) }
        Column(Modifier.fillMaxSize()) {
            LazyColumnPage(Modifier.weight(1f)) {
                Text(androidx.compose.ui.text.buildAnnotatedString {
                    sentences.forEachIndexed { k, s -> if (k > 0) append(" "); append(styled(s, found(s)) { tip = it }) }
                }, fontFamily = serif, style = MaterialTheme.typography.bodyLarge, lineHeight = androidx.compose.ui.unit.TextUnit(26f, androidx.compose.ui.unit.TextUnitType.Sp))
                if (answer.isBlank()) Text("ИИ ищет трудные слова…", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Подчёркнутые слова — с подсказкой. Коснись слова.", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.animation.AnimatedVisibility(tip != null) {
                val (w, m) = tip ?: ("" to "")
                Surface(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
                    Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(w, style = MaterialTheme.typography.titleMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            Text(m, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(onClick = { tip = null }) { Icon(Icons.Rounded.Close, "Закрыть") }
                    }
                }
            }
        }
    }
}

@Composable
private fun LazyColumnPage(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp, 4.dp, 16.dp, 24.dp), content = content)

@Composable
private fun SentenceSheet(s: String, sys: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var out by remember(s) { mutableStateOf("") }
    LaunchedEffect(s) {
        runCatching {
            Ai.get(ctx).streamFor(AiTask.PAGE, sys, "Объясни это предложение: смысл, трудные слова, к чему оно в сцене. Коротко.\n\n$s", maxOut = 400)
                .collect { out = visibleAnswer(it) }
        }.onFailure { if (it is CancellationException) throw it; out = it.message ?: "Ошибка" }
    }
    CloseableSheet(onDismiss) {
        Text("«$s»", Modifier.padding(end = 0.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        if (out.isBlank()) androidx.compose.material3.LinearWavyProgressIndicator(Modifier.fillMaxWidth()) else RichAnswer(out)
    }
}
