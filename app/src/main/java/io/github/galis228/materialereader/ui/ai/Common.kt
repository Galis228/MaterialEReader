package io.github.galis228.materialereader.ui.ai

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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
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
class BookCtx(val entry: BookEntry, val intel: Intel, val readTo: Int)

@Composable
fun rememberBookCtx(bookId: String): BookCtx? {
    val ctx = LocalContext.current
    val repo = remember { IntelRepo.get(ctx) }
    val books by remember { Library.get(ctx) }.books.collectAsState()
    val entry = books.firstOrNull { it.id == bookId }
    val version by repo.version.collectAsState()
    val intel by produceState<Intel?>(null, bookId, version) { value = repo.snapshot(bookId) }
    val e = entry ?: return null
    val i = intel ?: return null
    return BookCtx(e, i, i.readTo)
}

fun toast(ctx: android.content.Context, msg: String) = Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()

/** The family/side color: the same group always gets the same color. */
private val palette = listOf(0xFFB3261E, 0xFF1E5AA8, 0xFF7B4BA0, 0xFF2E7D32, 0xFF8D5A00, 0xFF00796B, 0xFFC2185B, 0xFF5B6300, 0xFF3F51B5, 0xFF6D4C41)
fun groupColor(group: String): Color = if (group.isBlank()) Color(0xFF6750A4) else Color(palette[Math.floorMod(group.lowercase().hashCode(), palette.size)])
fun initials(n: String) = n.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1).uppercase() }

@Composable
fun Avatar(name: String, color: Color, size: Int = 32, modifier: Modifier = Modifier) {
    Box(modifier.size(size.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
        Text(initials(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size * .38f).sp, maxLines = 1)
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
@Composable
fun MomentSlider(intel: Intel, value: Int, onChange: (Int) -> Unit, label: String = "Момент") {
    val units = intel.units
    val last = units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    if (units.isEmpty()) return
    Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("$label: ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(units.getOrNull(value)?.title?.take(32) ?: "", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false))
            if (value == last) Text(" · ты здесь", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Slider(value = value.toFloat(), onValueChange = { onChange(it.toInt().coerceIn(0, last)) }, valueRange = 0f..maxOf(1, last).toFloat(),
                steps = (last - 1).coerceIn(0, 200), modifier = Modifier.weight(1f), enabled = last > 0)
            if (last < units.size - 1) Icon(Icons.Rounded.Lock, "Дальше не прочитано", Modifier.padding(start = 6.dp).size(18.dp), tint = MaterialTheme.colorScheme.outline)
        }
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
                LinearProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.fillMaxWidth())
                Text("ИИ читает книгу: ${pr.done} из ${pr.total} частей", style = MaterialTheme.typography.labelLarge)
            }
            else -> {
                pr?.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(onClick = { repo.update(bookId, (entry?.position ?: 0) + 1) }) { Text("Прочитать книгу до моего места") }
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
        LinearProgressIndicator(progress = { if (pr.total == 0) 0f else pr.done.toFloat() / pr.total }, Modifier.weight(1f))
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
