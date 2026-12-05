@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import io.github.galis228.materialereader.ui.foldContains
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import kotlinx.coroutines.launch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRepo
import io.github.galis228.materialereader.data.BookEntry
import io.github.galis228.materialereader.data.Library

/** Shared-element scopes for the tile → screen container transform, provided by the navigation host. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalShared = staticCompositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnim = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Gives this element a shared bounds [key]: a tile and the screen it opens share one, and the tile grows into the screen. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedTool(key: String): Modifier {
    val s = LocalShared.current ?: return this
    val a = LocalNavAnim.current ?: return this
    return with(s) {
        this@sharedTool.sharedBounds(
            rememberSharedContentState(key), a,
            enter = androidx.compose.animation.fadeIn(tween(240, 120)), exit = androidx.compose.animation.fadeOut(tween(120)),
            resizeMode = SharedTransitionScope.ResizeMode.RemeasureToBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(24.dp)),
        )
    }
}

/** What the AI screens of a book need: the book, how far it's read and a safe copy of the intel (reloaded on change). */
class BookCtx(val entry: BookEntry, val intel: Intel, val readTo: Int, val hidden: Boolean = false)

/** The reader chose to see everything the AI read, past their own place (per book). */
fun spoilersShown(ctx: android.content.Context, bookId: String) = ctx.getSharedPreferences("ai_seen", 0).getBoolean("spoil_$bookId", false)
fun setSpoilersShown(ctx: android.content.Context, bookId: String, on: Boolean) = ctx.getSharedPreferences("ai_seen", 0).edit().putBoolean("spoil_$bookId", on).apply()

@Composable
fun rememberBookCtx(bookId: String): BookCtx? {
    val ctx = LocalContext.current
    val repo = remember { IntelRepo.get(ctx) }
    val books by remember { Library.get(ctx) }.books.collectAsState()
    val entry = books.firstOrNull { it.id == bookId }
    val version by repo.version.collectAsState()
    // nothing past the reader's place, even when the AI has read further — unless they asked to see it
    val pos = entry?.position ?: 0
    var reveal by remember(bookId) { mutableStateOf(spoilersShown(ctx, bookId)) }
    LaunchedEffect(version) { reveal = spoilersShown(ctx, bookId) }
    val intel by produceState<Pair<Intel, Boolean>?>(null, bookId, version, pos, reveal) {
        value = repo.snapshot(bookId).let { it to (!reveal && it.cutAt(pos)) }
    }
    val e = entry ?: return null
    val (i, hidden) = intel ?: return null
    return BookCtx(e, i, i.readTo, hidden)
}

/** A part's title; parts of earlier volumes of the series (index -1) read «Прошлые тома». */
fun Intel.partTitle(u: Int): String = if (u < 0) "Прошлые тома" else units.getOrNull(u)?.title ?: "Часть ${u + 1}"

fun toast(ctx: android.content.Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

/** The family/side color: the same group always gets the same color. */
private val palette = listOf(0xFFB3261E, 0xFF1E5AA8, 0xFF7B4BA0, 0xFF2E7D32, 0xFF8D5A00, 0xFF00796B, 0xFFC2185B, 0xFF5B6300, 0xFF3F51B5, 0xFF6D4C41)
fun groupColor(group: String): Color = if (group.isBlank()) Color(0xFF7A7287) else Color(palette[Math.floorMod(group.lowercase().hashCode(), palette.size)])
fun initials(n: String) = n.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

@Composable
fun Avatar(name: String, color: Color, size: Int = 32, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        // the nameless narrator of a book told by «я»
        Text(if (name == io.github.galis228.materialereader.ai.NARRATOR) "Я" else initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size * .38f).sp, maxLines = 1)
    }
}

/** A tool screen: a top bar with back and title, the content below. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolScaffold(title: String, sub: String, sharedKey: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxSize().sharedTool(sharedKey), color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))) {
            TopAppBar(
                title = { Column { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis); if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
                actions = actions,
            )
            content()
        }
    }
}

/** A bottom sheet with a close cross in the corner. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloseableSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    io.github.galis228.materialereader.ui.XSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).navigationBarsPadding(), content = content)
    }
}

/**
 * "As of" slider over the book's parts, up to where it's been read: no further, no spoilers.
 * [value] and the result are unit indexes.
 */
/**
 * «На момент»: the part of the book a tool shows. A smooth slider (no row of dots), the part's title above it;
 * the pencil renames the part when its title is unhelpful.
 */
@Composable
fun MomentSlider(intel: Intel, value: Int, onChange: (Int) -> Unit, label: String = "На момент") {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val units = intel.units
    val last = units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    if (units.isEmpty()) return
    var rename by remember { mutableStateOf(false) }
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(units.getOrNull(value)?.title ?: "", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
            if (value == last) Text(" · ты здесь", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1)
            IconButton(onClick = { rename = true }, Modifier.size(32.dp)) { Icon(Icons.Rounded.Edit, "Переименовать часть", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (last > 0) Slider(value = value.toFloat(), onValueChange = { v -> (v + .5f).toInt().coerceIn(0, last).let { if (it != value) onChange(it) } },
                valueRange = 0f..last.toFloat(), modifier = Modifier.weight(1f))
            else Text("Пока прочитана одна часть", Modifier.weight(1f).padding(vertical = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (last < units.size - 1) Icon(Icons.Rounded.Lock, "Дальше не прочитано", Modifier.padding(start = 6.dp).size(18.dp), tint = MaterialTheme.colorScheme.outline)
        }
    }
    if (rename) {
        var t by remember { mutableStateOf(units.getOrNull(value)?.title ?: "") }
        AlertDialog(onDismissRequest = { rename = false }, title = { Text("Название части") },
            text = { OutlinedTextField(t, { t = it }, singleLine = true, placeholder = { Text("Например, «Глава 3. Флоренция»") }) },
            confirmButton = { TextButton(onClick = { scope.launch { IntelRepo.get(ctx).renameUnit(intel.bookId, value, t) }; rename = false }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Отмена") } })
    }
}

/** How [viewer] sees the other end of a tie: «Джованни Аудиторе» — «отец». */
fun seen(intel: Intel, r: io.github.galis228.materialereader.ai.IRel, viewer: String): Pair<String, String> =
    io.github.galis228.materialereader.ai.IntelRules.seen(r, viewer) { n -> intel.people[n]?.sex ?: "" }

/** The ties of [name] at a moment, one line per other person: «Джованни — отец · Клаудия — сестра». */
fun tiesOf(intel: Intel, name: String, rels: List<io.github.galis228.materialereader.ai.IRel>): List<Pair<String, String>> =
    rels.filter { it.a == name || it.b == name }.map { seen(intel, it, name) }.groupBy { it.first }
        .map { (other, ws) -> other to ws.map { it.second }.distinct().joinToString(", ") }

/**
 * Fixing what the AI got wrong about a person, by a long press anywhere a person is shown:
 * the same as someone else, not a person, rename, family, episodic. The AI follows these from then on.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PersonFixSheet(bookId: String, intel: Intel, name: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { IntelRepo.get(ctx) }
    val p = intel.people[name] ?: return
    var mode by remember { mutableStateOf("") }
    CloseableSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Avatar(p.name, groupColor(p.group), 40)
            Column(Modifier.padding(start = 12.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("ИИ ошибся? Исправь — он запомнит", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(8.dp))
        when (mode) {
            "same" -> {
                var q by remember { mutableStateOf("") }
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Кто это на самом деле?") }, singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, null) })
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    intel.people.values.filter { it.name != name && (q.isBlank() || foldContains(it.name, q) || it.aliases.any { a -> foldContains(a, q) }) }
                        .sortedByDescending { it.mentions }.take(30).forEach { o ->
                            ListItem(headlineContent = { Text(o.name) }, supportingContent = { Text(o.about, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                leadingContent = { Avatar(o.name, groupColor(o.group), 32) },
                                modifier = Modifier.clickable { scope.launch { repo.samePerson(bookId, name, o.name) }; onDismiss() })
                        }
                }
            }
            "rename" -> {
                var t by remember { mutableStateOf(name) }
                OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Имя") })
                Button(onClick = { scope.launch { repo.renamePerson(bookId, name, t) }; onDismiss() }, Modifier.padding(top = 8.dp)) { Text("Сохранить") }
            }
            "family" -> {
                var t by remember { mutableStateOf(p.group) }
                OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(if (intel.groupsMode) "Группа" else "Семья или сторона") }, placeholder = { Text("пусто — без семьи") })
                FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    intel.families.forEach { f -> SuggestionChip(onClick = { t = f }, label = { Text(f) }, icon = { Box(Modifier.size(10.dp).clip(CircleShape).background(groupColor(f))) }) }
                }
                Button(onClick = { scope.launch { repo.setFamily(bookId, name, t) }; onDismiss() }, Modifier.padding(top = 8.dp)) { Text("Сохранить") }
            }
            else -> {
                ListItem(headlineContent = { Text("Это тот же, что…") }, supportingContent = { Text("Склеить с другим персонажем") }, leadingContent = { Icon(Icons.Rounded.MergeType, null) }, modifier = Modifier.clickable { mode = "same" })
                ListItem(headlineContent = { Text("Переименовать") }, leadingContent = { Icon(Icons.Rounded.Edit, null) }, modifier = Modifier.clickable { mode = "rename" })
                ListItem(headlineContent = { Text(if (intel.groupsMode) "Группа" else "Семья или сторона") }, supportingContent = { Text(p.group.ifBlank { "не указана" }) }, leadingContent = { Icon(Icons.Rounded.Groups, null) }, modifier = Modifier.clickable { mode = "family" })
                ListItem(headlineContent = { Text(if (p.minor) "Не эпизодический" else "Эпизодический") }, supportingContent = { Text(if (p.minor) "Показывать среди всех" else "Свернуть в «Эпизодические»") },
                    leadingContent = { Icon(Icons.Rounded.VisibilityOff, null) }, modifier = Modifier.clickable { scope.launch { if (p.minor) repo.edit(bookId) { i -> i.people[name]?.cameo = false }; repo.setMinor(bookId, name, !p.minor) }; onDismiss() })
                ListItem(headlineContent = { Text(if (p.cameo) "Действует в сюжете" else "Только упоминается") },
                    supportingContent = { Text(if (p.cameo) "Вернуть к персонажам" else "Историческое лицо или знаменитость, на кого лишь ссылаются") },
                    leadingContent = { Icon(Icons.Rounded.FormatQuote, null) },
                    modifier = Modifier.clickable { scope.launch { repo.edit(bookId) { i -> i.people[name]?.let { it.cameo = !p.cameo; it.minor = !p.cameo } } }; onDismiss() })
                ListItem(headlineContent = { Text("Не персонаж", color = MaterialTheme.colorScheme.error) }, supportingContent = { Text("Убрать и больше не добавлять") },
                    leadingContent = { Icon(Icons.Rounded.PersonOff, null, tint = MaterialTheme.colorScheme.error) }, modifier = Modifier.clickable { scope.launch { repo.notPerson(bookId, name) }; onDismiss() })
            }
        }
    }
}

/** The same for a place: the same as another place, or not a place at all. */
@Composable
fun PlaceFixSheet(bookId: String, intel: Intel, name: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { IntelRepo.get(ctx) }
    var same by remember { mutableStateOf(false) }
    CloseableSheet(onDismiss) {
        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text("ИИ ошибся? Исправь — он запомнит", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (same) Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
            intel.places.values.filter { it.name != name }.sortedByDescending { it.units.size }.forEach { o ->
                ListItem(headlineContent = { Text(o.name) }, modifier = Modifier.clickable { scope.launch { repo.samePlace(bookId, name, o.name) }; onDismiss() })
            }
        } else {
            ListItem(headlineContent = { Text("Это то же место, что…") }, leadingContent = { Icon(Icons.Rounded.MergeType, null) }, modifier = Modifier.clickable { same = true })
            ListItem(headlineContent = { Text("Не место", color = MaterialTheme.colorScheme.error) }, supportingContent = { Text("Убрать и больше не добавлять") },
                leadingContent = { Icon(Icons.Rounded.WrongLocation, null, tint = MaterialTheme.colorScheme.error) }, modifier = Modifier.clickable { scope.launch { repo.notPlace(bookId, name) }; onDismiss() })
        }
    }
}

/** A thin progress line without the stop dot and gaps of the Material bar. */
@Composable
fun ThinBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = .18f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
    }
}

/** Shown while the AI has nothing yet for this book. */
@Composable
fun IntelEmpty(bookId: String, text: String) {
    val ctx = LocalContext.current
    val repo = remember { IntelRepo.get(ctx) }
    val p by repo.progress.collectAsState()
    val pr = p[bookId]
    val entry = remember(bookId) { Library.get(ctx).entry(bookId) }
    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        when {
            pr?.running == true -> {
                androidx.compose.material3.LinearWavyProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.fillMaxWidth())
                Text("ИИ читает книгу: ${pr.done} из ${pr.total} частей", style = MaterialTheme.typography.labelLarge)
            }
            else -> {
                pr?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                val scope = rememberCoroutineScope()
                Button(onClick = { repo.update(bookId, (entry?.position ?: 0) + 1) }) { Text("Прочитать книгу до моего места") }
                OutlinedButton(onClick = { scope.launch { repo.update(bookId, repo.firstPartEnd(bookId)) } }) { Text("Сначала попробовать на одной главе") }
            }
        }
    }
}

/** A row of an updating label: "ИИ дочитывает: 3 из 7" with a stop button. */
@Composable
fun IntelProgressBar(bookId: String) {
    val ctx = LocalContext.current
    val repo = remember { IntelRepo.get(ctx) }
    val p by repo.progress.collectAsState()
    val pr = p[bookId] ?: return
    if (!pr.running) return
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.LinearWavyProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.weight(1f))
        Text("  ${pr.done}/${pr.total}", style = MaterialTheme.typography.labelMedium)
        TextButton(onClick = { repo.cancel(bookId) }) { Text("Стоп") }
    }
}

/**
 * The "as of" part index for a tool: starts at where the AI has read to, and keeps following it
 * as the AI reads on — unless the reader moved it back on purpose.
 */
@Composable
fun rememberMoment(bookId: String, intel: Intel): MutableIntState {
    val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    val st = androidx.compose.runtime.saveable.rememberSaveable(bookId) { mutableIntStateOf(last) }
    var prev by remember(bookId) { mutableIntStateOf(last) }
    LaunchedEffect(last) {
        if (st.intValue == prev || st.intValue > last) st.intValue = last
        prev = last
    }
    return st
}

/** The moment as one chip: «Глава 3 · ты здесь ▾»; tapping opens the slider, a play-through and renaming. */
@Composable
fun MomentChip(intel: Intel, value: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val units = intel.units
    if (units.isEmpty()) return
    val last = units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    var open by remember { mutableStateOf(false) }
    var playing by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        if (value >= last) onChange(0)
        var v = if (value >= last) 0 else value
        while (playing && v < last) { kotlinx.coroutines.delay(900); v++; onChange(v) }
        playing = false
    }
    Box(modifier) {
        AssistChip(onClick = { open = true }, label = {
            Text((units.getOrNull(value)?.title ?: "") + if (value == last) " · ты здесь" else "", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }, leadingIcon = { Icon(Icons.Rounded.MenuBook, null, Modifier.size(18.dp)) }, trailingIcon = { Icon(Icons.Rounded.ArrowDropDown, null) })
        DropdownMenu(open, { open = false; playing = false }, Modifier.widthIn(min = 280.dp)) {
            Column(Modifier.padding(16.dp, 8.dp).width(300.dp)) {
                Text("На момент: " + (units.getOrNull(value)?.title ?: ""), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 2)
                Text("Часть ${value + 1} из ${last + 1}" + if (last < units.size - 1) " · дальше ещё не прочитано" else "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (last > 0) Slider(value = value.toFloat(), onValueChange = { v -> playing = false; (v + .5f).toInt().coerceIn(0, last).let { if (it != value) onChange(it) } }, valueRange = 0f..last.toFloat())
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (last > 0) FilledTonalIconButton(onClick = { playing = !playing }) { Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Пауза" else "Проиграть по частям") }
                    TextButton(onClick = { playing = false; onChange(last) }, enabled = value != last) { Text("Где я сейчас") }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = { rename = true }) { Icon(Icons.Rounded.Edit, "Переименовать часть") }
                }
            }
        }
    }
    if (rename) {
        var t by remember { mutableStateOf(units.getOrNull(value)?.title ?: "") }
        AlertDialog(onDismissRequest = { rename = false }, title = { Text("Название части") },
            text = { OutlinedTextField(t, { t = it }, singleLine = true, placeholder = { Text("Например, «Глава 3. Флоренция»") }) },
            confirmButton = { TextButton(onClick = { scope.launch { IntelRepo.get(ctx).renameUnit(intel.bookId, value, t) }; rename = false }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("Отмена") } })
    }
}
