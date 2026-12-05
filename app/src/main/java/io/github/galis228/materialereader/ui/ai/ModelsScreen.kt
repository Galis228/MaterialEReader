package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.ai.ModelRef
import java.util.Locale

/** «Модели ИИ»: which model does which job, what it costs, «Всё офлайн», presets and series memory. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ModelsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val ai = remember { Ai.get(ctx) }
    val repo = remember { IntelRepo.get(ctx) }
    var tick by remember { mutableIntStateOf(0) }
    val choices by produceState(listOf(ModelRef("auto")), tick) { value = ai.choices() }
    val picks = remember(tick) { AiTask.entries.associateWith { ai.modelFor(it) } }
    var offline by remember { mutableStateOf(ai.allOffline) }
    var series by remember { mutableStateOf(repo.seriesMemory) }
    var addApi by remember { mutableStateOf(false) }
    val api = remember { ai.settings.api }
    // a novel of ~600 pages read through the whole pipeline: ~1.2M chars ≈ 380k tokens
    val novelTokens = 380_000.0
    fun cost(t: AiTask, m: ModelRef): Double? {
        val id = when { m.isLocal -> return 0.0; m.isAuto -> if (api.ready) "api:" + api.model else return null; else -> m.id }
        val (i, o) = IntelRepo.price(id.substringAfter(':'))
        return (novelTokens * 1.3 * i + novelTokens * .3 * o) / 1e6 * (AiTask.share[t] ?: .05) * 2.2
    }
    fun preset(kind: Int) {
        val local = choices.firstOrNull { it.id == "nano" } ?: choices.firstOrNull { it.isLocal }
        val cloud = choices.filter { it.id.startsWith("api:") }
        val cheap = cloud.minByOrNull { IntelRepo.price(it.id.substringAfter(':')).first }
        val best = cloud.maxByOrNull { IntelRepo.price(it.id.substringAfter(':')).first }
        AiTask.entries.forEach { t ->
            val m = when (kind) {
                0 -> if (t.heavy <= 2) local ?: cheap else cheap ?: local
                1 -> if (t.heavy <= 3) local ?: cheap else cheap ?: local
                else -> best ?: local
            } ?: ModelRef("auto")
            ai.setModel(t, m)
        }
        tick++
        toast(ctx, listOf("Как рекомендуем", "Подешевле", "Лучшее качество")[kind] + ": готово")
    }
    val total = AiTask.entries.sumOf { cost(it, picks[it]!!) ?: 0.0 }
    ToolScaffold("Модели ИИ", "своя модель для каждой задачи", "models", onBack) {
        LazyColumn(contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Text(if (offline) "Всё на телефоне — бесплатно" else "≈ ${money(total)} за роман целиком", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Примерно, для книги на ~600 страниц, если включить все функции. Локальные модели — бесплатно и без сети.", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.WifiOff, null); Text("  Всё офлайн", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Switch(offline, { offline = it; ai.allOffline = it })
                        }
                    }
                }
            }
            item {
                var limit by remember { mutableStateOf(io.github.galis228.materialereader.ai.Spend.limit(ctx)) }
                val spent = remember { io.github.galis228.materialereader.ai.Spend.thisMonth(ctx) }
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Лимит в месяц", fontWeight = FontWeight.SemiBold)
                        Text("В этом месяце облако стоило примерно ${money(spent)}" + if (limit > 0) " из ${money(limit)}" else "",
                            style = MaterialTheme.typography.bodySmall)
                        if (limit > 0) androidx.compose.material3.LinearProgressIndicator(progress = { (spent / limit).toFloat().coerceIn(0f, 1f) },
                            Modifier.fillMaxWidth().padding(vertical = 6.dp))
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0.0, 1.0, 3.0, 5.0, 10.0, 20.0).forEach { v ->
                                androidx.compose.material3.FilterChip(selected = limit == v, onClick = { limit = v; io.github.galis228.materialereader.ai.Spend.setLimit(ctx, v) },
                                    label = { Text(if (v == 0.0) "Без лимита" else "$" + v.toInt()) })
                            }
                        }
                        Text("При 80% придёт предупреждение, при 100% облачные запросы остановятся до следующего месяца. Модели на телефоне работают всегда.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            item {
                Text("Наборы", style = MaterialTheme.typography.titleSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    listOf("Как рекомендуем", "Подешевле", "Лучшее качество").forEachIndexed { i, l -> SuggestionChip(onClick = { preset(i) }, label = { Text(l) }) }
                }
                Text("Рекомендуем: простое (слова, разбор страницы, пересказы) — на телефоне, тяжёлое (карта, хронология, вопросы) — в облаке.", Modifier.padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(AiTask.entries, key = { it.name }) { t ->
                val m = picks[t]!!
                var menu by remember { mutableStateOf(false) }
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.label, fontWeight = FontWeight.SemiBold)
                            Text(t.hint + " · сложность " + "●".repeat(t.heavy) + "○".repeat(4 - t.heavy), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            FilterChip(true, { menu = true }, label = { Text(m.name, maxLines = 1) },
                                leadingIcon = { Icon(if (m.isLocal) Icons.Rounded.PhoneAndroid else if (m.isAuto) Icons.Rounded.Tune else Icons.Rounded.Cloud, null, Modifier.size(16.dp)) },
                                trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) })
                            DropdownMenu(menu, { menu = false }) {
                                choices.forEach { c ->
                                    DropdownMenuItem(text = { Column { Text(c.name); Text(cost(t, c)?.let { if (it == 0.0) "бесплатно, на телефоне" else "≈ ${money(it)} за роман" } ?: "по общим настройкам", style = MaterialTheme.typography.labelSmall) } },
                                        leadingIcon = { Icon(if (c.isLocal) Icons.Rounded.PhoneAndroid else if (c.isAuto) Icons.Rounded.Tune else Icons.Rounded.Cloud, null) },
                                        trailingIcon = { if (c == m) Icon(Icons.Rounded.Check, null) },
                                        onClick = { menu = false; ai.setModel(t, c); tick++ })
                                }
                                if (api.ready) DropdownMenuItem(text = { Text("Другая облачная модель…") }, leadingIcon = { Icon(Icons.Rounded.Add, null) }, onClick = { menu = false; addApi = true })
                            }
                        }
                    }
                    val c = cost(t, m)
                    if (c != null && c > 0) Text("≈ ${money(c)} за роман", Modifier.padding(start = 14.dp, bottom = 10.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Память серии", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                            Switch(series, { series = it; repo.seriesMemory = it })
                        }
                        Text("Во втором томе персонажи, связи, важные события, места и справочник прошлых томов уже на месте, а ИИ читает новый том, зная героев. Порядок томов задаётся в «Серия и порядок книг» в меню книги.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            item {
                Text("Экономия токенов включена всегда: книга читается один раз по мере чтения, задачи одной модели идут одним запросом, а уже прочитанное не отправляется заново.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (addApi) {
        var name by remember { mutableStateOf("") }
        AlertDialog(onDismissRequest = { addApi = false }, title = { Text("Облачная модель") },
            text = { OutlinedTextField(name, { name = it }, placeholder = { Text("например, gpt-4.1-nano") }, singleLine = true) },
            confirmButton = { TextButton(enabled = name.isNotBlank(), onClick = { ai.addApiModel(name); addApi = false; tick++; toast(ctx, "Добавлено — выбери её у задачи") }) { Text("Добавить") } },
            dismissButton = { TextButton(onClick = { addApi = false }) { Text("Отмена") } })
    }
}

internal fun money(d: Double) = if (d < 0.01) "<$0.01" else "$" + String.format(Locale.US, if (d < 1) "%.2f" else "%.1f", d)
