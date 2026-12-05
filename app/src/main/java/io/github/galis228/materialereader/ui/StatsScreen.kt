package io.github.galis228.materialereader.ui

import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.data.Stats
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** Reading stats: today, streak, the last week, the yearly goal and the year in review. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val stats = remember { Stats.get(ctx) }
    val rev by stats.rev.collectAsState()
    val books by Library.get(ctx).books.collectAsState()
    val year = LocalDate.now().year
    val week = remember(rev) { stats.lastDays(7) }
    val yearDays = remember(rev) { stats.yearDays(year) }
    val finishedThisYear = books.filter { it.finishedAt > 0 && java.time.Instant.ofEpochMilli(it.finishedAt).atZone(java.time.ZoneId.systemDefault()).year == year }
    val goal = remember(rev) { stats.yearGoal }
    val cs = MaterialTheme.colorScheme

    Scaffold(topBar = {
        TopAppBar(title = { Text("Статистика") }, navigationIcon = { if (!LocalInTab.current) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } })
    }) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val today = week.last()
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Tile("${(today.millis / 60_000).toInt()} мин", "сегодня", Modifier.weight(1f))
                Tile("${stats.streak()}", "дней подряд", Modifier.weight(1f))
                Tile("${stats.bestStreak()}", "лучшая серия", Modifier.weight(1f))
            }

            Section("Цель на день") {
                val dayGoal = remember(rev) { stats.dayGoal }
                val todayMin = (today.millis / 60_000).toInt()
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    val ring = cs.primary; val track = cs.surfaceContainerHighest
                    val k = if (dayGoal <= 0) 0f else (todayMin.toFloat() / dayGoal).coerceIn(0f, 1f)
                    Box(Modifier.size(84.dp).semantics(mergeDescendants = true) {
                        contentDescription = if (dayGoal <= 0) "Сегодня $todayMin минут" else "Сегодня $todayMin из $dayGoal минут"
                    }, contentAlignment = Alignment.Center) {
                        Canvas(Modifier.fillMaxSize()) {
                            val st = androidx.compose.ui.graphics.drawscope.Stroke(10.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                            val inset = 5.dp.toPx()
                            val sz = Size(size.width - inset * 2, size.height - inset * 2)
                            drawArc(track, 0f, 360f, false, Offset(inset, inset), sz, style = st)
                            if (k > 0f) drawArc(ring, -90f, 360f * k, false, Offset(inset, inset), sz, style = st)
                        }
                        Text(if (k >= 1f) "✓" else "$todayMin", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(if (dayGoal <= 0) "Без цели" else "$todayMin из $dayGoal мин", style = MaterialTheme.typography.titleMedium)
                        Text(when {
                            dayGoal <= 0 -> "Поставь цель — кольцо будет заполняться за день"
                            k >= 1f -> "Цель на сегодня выполнена · дней подряд: ${stats.goalStreak()}"
                            else -> "Осталось ${dayGoal - todayMin} мин · дней подряд: ${stats.goalStreak()}"
                        }, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { stats.dayGoal = (dayGoal - 5).coerceAtLeast(0) }) { Icon(Icons.Rounded.Remove, "Меньше") }
                    FilledTonalIconButton(onClick = { stats.dayGoal = dayGoal + 5 }) { Icon(Icons.Rounded.Add, "Больше") }
                }
            }

            Section("Неделя") {
                val max = (week.maxOf { it.millis }.coerceAtLeast(10 * 60_000L)).toFloat()
                val bar = cs.primary; val track = cs.surfaceContainerHighest
                Canvas(Modifier.fillMaxWidth().height(120.dp)) {
                    val gap = 10.dp.toPx()
                    val w = (size.width - gap * 6) / 7
                    week.forEachIndexed { i, d ->
                        val x = i * (w + gap)
                        drawRoundRect(track, Offset(x, 0f), Size(w, size.height), CornerRadius(8.dp.toPx()))
                        val h = size.height * (d.millis / max)
                        if (h > 0f) drawRoundRect(bar, Offset(x, size.height - h), Size(w, h), CornerRadius(8.dp.toPx()))
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { d ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.forLanguageTag("ru")), style = MaterialTheme.typography.labelSmall)
                            Text("${(d.millis / 60_000).toInt()}", style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }

            Section("Цель на $year год") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${finishedThisYear.size} из $goal книг", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    FilledTonalIconButton(onClick = { stats.yearGoal = goal - 1 }) { Icon(Icons.Rounded.Remove, "Меньше") }
                    FilledTonalIconButton(onClick = { stats.yearGoal = goal + 1 }) { Icon(Icons.Rounded.Add, "Больше") }
                }
                LinearProgressIndicator(progress = { (finishedThisYear.size.toFloat() / goal).coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
                val dayOfYear = LocalDate.now().dayOfYear
                val expected = goal * dayOfYear / LocalDate.now().lengthOfYear().toFloat()
                Text(
                    when {
                        finishedThisYear.size >= goal -> "Цель выполнена!"
                        finishedThisYear.size + 0.5f >= expected -> "Идёшь по плану"
                        else -> "Чтобы успеть, нужно ещё ${goal - finishedThisYear.size} — примерно по книге в ${((LocalDate.now().lengthOfYear() - dayOfYear) / (goal - finishedThisYear.size).coerceAtLeast(1))} дн."
                    },
                    style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant,
                )
            }

            Section("Итоги $year года") {
                val hours = yearDays.sumOf { it.millis } / 3_600_000.0
                val words = yearDays.sumOf { it.words.toLong() }
                val best = yearDays.maxByOrNull { it.millis }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Tile(if (hours < 10) "%.1f".format(hours) else "${hours.roundToInt()}", "часов", Modifier.weight(1f))
                    Tile("${finishedThisYear.size}", "книг дочитано", Modifier.weight(1f))
                    Tile(if (words >= 10_000) "${words / 1000}k" else "$words", "слов", Modifier.weight(1f))
                }
                Text("Дней с чтением: ${yearDays.count { it.millis >= 60_000L }}", style = MaterialTheme.typography.bodyMedium)
                best?.takeIf { it.millis > 0 }?.let {
                    Text("Самый читательский день: ${it.date.dayOfMonth} ${it.date.month.getDisplayName(TextStyle.FULL, Locale.forLanguageTag("ru"))} — ${(it.millis / 60_000)} мин",
                        style = MaterialTheme.typography.bodyMedium)
                }
                val authors = remember(rev) { stats.topAuthors(year) }
                if (authors.isNotEmpty()) {
                    Text("Любимые авторы", style = MaterialTheme.typography.titleSmall)
                    authors.forEachIndexed { i, (a, ms) -> Text("${i + 1}. $a — ${(ms / 60_000)} мин", style = MaterialTheme.typography.bodyMedium) }
                }
                if (finishedThisYear.isNotEmpty()) {
                    Text("Дочитано", style = MaterialTheme.typography.titleSmall)
                    finishedThisYear.sortedBy { it.finishedAt }.forEach { Text("· ${it.title}", style = MaterialTheme.typography.bodyMedium) }
                }
            }
            Section("Достижения") {
                val list = remember(rev, books) { io.github.galis228.materialereader.data.Achievements.all(ctx) }
                Text("Уровней: ${list.sumOf { it.level }} из ${list.sumOf { it.tiers.size }} · открыто ${list.count { it.done }} из ${list.size}",
                    style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                var open by remember { mutableStateOf<io.github.galis228.materialereader.data.Achievement?>(null) }
                list.groupBy { it.group }.forEach { (group, items) ->
                    if (group.isNotEmpty()) Text(group, style = MaterialTheme.typography.titleSmall, color = cs.primary)
                    items.sortedWith(compareByDescending<io.github.galis228.materialereader.data.Achievement> { it.level }.thenByDescending { it.fraction })
                        .chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { a -> Badge(a, Modifier.weight(1f)) { open = a } }
                                if (row.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                }
                open?.let { a -> AchievementLadder(a) { open = null } }
            }
            Section("История чтения") { ReadingHistory(books) }
            Spacer(Modifier.height(24.dp))
        }
    }
}

/** A feed by day: time and words read, books finished, quotes saved. */
@Composable
private fun ReadingHistory(books: List<io.github.galis228.materialereader.data.BookEntry>) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cs = MaterialTheme.colorScheme
    var n by remember { mutableStateOf(14) }
    val zone = java.time.ZoneId.systemDefault()
    fun day(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    val stats = remember { io.github.galis228.materialereader.data.Stats.get(ctx) }
    val daysList = stats.lastDays(120).reversed()
    val finished = books.filter { it.finishedAt > 0 }.groupBy { day(it.finishedAt) }
    val quotes = books.flatMap { b -> b.highlights.map { day(it.createdAt) to b.title } }.groupBy({ it.first }, { it.second })
    val active = daysList.filter { it.millis >= 60_000 || finished[it.date] != null || quotes[it.date] != null }
    if (active.isEmpty()) { Text("Здесь появится лента твоего чтения по дням.", color = cs.onSurfaceVariant); return }
    val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMMM, EEEE", Locale.forLanguageTag("ru"))
    active.take(n).forEach { d ->
        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(if (d.date == LocalDate.now()) "Сегодня" else if (d.date == LocalDate.now().minusDays(1)) "Вчера" else d.date.format(fmt),
                style = MaterialTheme.typography.labelLarge, color = cs.primary)
            if (d.millis >= 60_000) Text("⏱ ${d.millis / 60_000} мин" + if (d.words > 0) " · ${d.words} слов" else "", style = MaterialTheme.typography.bodyMedium)
            finished[d.date]?.forEach { Text("🏁 Дочитана «${it.title}»", style = MaterialTheme.typography.bodyMedium) }
            quotes[d.date]?.groupingBy { it }?.eachCount()?.forEach { (t, c) -> Text("✍️ $c ${if (c == 1) "выделение" else "выделений"} в «$t»", style = MaterialTheme.typography.bodyMedium) }
        }
    }
    if (active.size > n) TextButton(onClick = { n += 30 }) { Text("Показать ещё") }
}

@Composable
private fun Badge(a: io.github.galis228.materialereader.data.Achievement, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Card(onClick = onClick, modifier = modifier, shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = if (a.done) cs.tertiaryContainer else cs.surfaceContainerHighest)) {
        Column(Modifier.padding(12.dp)) {
            Text(a.icon, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.then(if (a.done) Modifier else Modifier.alpha(0.35f)))
            Text(a.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(if (a.done) "${a.medal} ${a.tierName} · ${a.level} из ${a.tiers.size}" else "Уровень 0 из ${a.tiers.size}",
                style = MaterialTheme.typography.labelMedium, color = if (a.done) cs.onTertiaryContainer else cs.onSurfaceVariant)
            Text(if (a.maxed) "Все уровни пройдены" else "Дальше: " + a.hint.replaceFirstChar { it.lowercase() }, style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            if (!a.maxed) {
                LinearProgressIndicator(progress = { a.fraction }, Modifier.fillMaxWidth().padding(top = 6.dp))
                Text("${io.github.galis228.materialereader.data.Achievement.fmt(a.have)} / ${io.github.galis228.materialereader.data.Achievement.fmt(a.need)}",
                    style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}

@Composable
private fun Tile(value: String, label: String, modifier: Modifier) {
    Card(modifier, shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(12.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Every level of one badge: reached ones ticked, the next with its progress. */
@Composable
private fun AchievementLadder(a: io.github.galis228.materialereader.data.Achievement, onDismiss: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        icon = { Text(a.icon, style = MaterialTheme.typography.headlineMedium) },
        title = { Text(a.title) },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Сейчас: ${io.github.galis228.materialereader.data.Achievement.fmt(a.have)}", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                a.tiers.forEachIndexed { i, need ->
                    val reached = a.have >= need
                    val lvl = i + 1
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(if (reached) io.github.galis228.materialereader.data.Achievement.MEDALS.getOrElse(i) { "🌟" } else "○", Modifier.padding(end = 8.dp))
                        Column(Modifier.weight(1f)) {
                            Text("$lvl. ${io.github.galis228.materialereader.data.Achievement.tierName(lvl)}", style = MaterialTheme.typography.labelLarge,
                                color = if (reached) cs.onSurface else cs.onSurfaceVariant)
                            Text(a.hintTpl.replace("%n", io.github.galis228.materialereader.data.Achievement.fmt(need)), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                        }
                        if (reached) Icon(Icons.Rounded.Done, null, tint = cs.primary)
                    }
                }
            }
        },
    )
}
