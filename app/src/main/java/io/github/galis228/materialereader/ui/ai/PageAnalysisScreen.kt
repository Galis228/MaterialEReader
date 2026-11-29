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
    LaunchedEffect(text, mode, deep) { if (text != null) run(mode, deep) }
    DisposableEffect(Unit) { onDispose { job?.cancel() } }
    ToolScaffold("Разбор страницы", entry?.title ?: "", "tool-page", onBack, actions = {
        IconButton(onClick = { showText = !showText }) { Icon(if (showText) Icons.Rounded.VisibilityOff else Icons.Rounded.Notes, "Текст страницы") }
    }) {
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
