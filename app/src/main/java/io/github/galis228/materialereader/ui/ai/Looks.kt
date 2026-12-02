@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.galis228.materialereader.data.Library
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/*
 * «Вид ИИ-разбора»: every AI screen of a book comes in a few looks, each with its own name.
 * The choice is kept for all books; the palette button on a screen switches it in place,
 * and the settings page shows every screen with live previews of its looks.
 */

class LookVar(val name: String, val about: String)
class LookScreen(val key: String, val title: String, val vars: List<LookVar>)

object AiLooks {
    val SCREENS = listOf(
        LookScreen("hub", "Меню ИИ книги", listOf(LookVar("Плитки", "Цветные плитки по две в ряд"), LookVar("Список", "Инструменты строками с живым превью"), LookVar("Журнал", "Главное крупно, остальное лентой"))),
        LookScreen("map", "Персонажи", listOf(LookVar("Связи", "Герой в центре, связи вокруг; семьи и список"), LookVar("Досье", "Один герой на экран: кто он, где появляется, события и связи"),
            LookVar("Стороны", "Кто за главного героя, кто против, и баланс сил"), LookVar("Действующие лица", "Как театральная программка: семьи, роли, появления"))),
        LookScreen("time", "Хронология", listOf(LookVar("Лента", "События по частям, фильтры по типам"), LookVar("Шкала", "Горизонтальная шкала: точки событий по частям"), LookVar("Метро", "У каждого героя своя линия, события — станции"))),
        LookScreen("recap", "Пересказы", listOf(LookVar("Главы", "Карточка на часть, длина на выбор"), LookVar("Карусель", "Одна часть на экран, листается"), LookVar("Конспект", "Как тетрадь: кто, что изменилось, вопрос"))),
        LookScreen("ref", "Справочник", listOf(LookVar("Статьи", "Поиск и фильтр по разделам"), LookVar("Алфавит", "Как указатель в конце книги: буквы сбоку"), LookVar("Вики", "Статья на весь экран, связанные — ссылками"))),
        LookScreen("places", "Карта мест", listOf(LookVar("Карта", "Иллюстрированный план с булавками"), LookVar("Путеводитель", "Места по порядку появления, с героями"), LookVar("Схема", "Места — станции, части — линии"))),
        LookScreen("themes", "Темы и мотивы", listOf(LookVar("График", "Плавные графики выбранных тем"), LookVar("Тепловая карта", "Темы × части: чем ярче, тем важнее"), LookVar("Пузыри", "Чем больше пузырь, тем важнее тема"))),
        LookScreen("plot", "Сюжет одним экраном", listOf(LookVar("Постер", "Вся книга одним плакатом"), LookVar("Комикс", "Сюжет полосой кадров"), LookVar("Дорога героя", "Путь героя с вехами"))),
        LookScreen("similar", "Похожие книги", listOf(LookVar("Подборка", "Карточка на книгу и почему советуют"), LookVar("Полка", "Корешки на полке, тап — подробнее"), LookVar("Почему похоже", "Общее с твоей книгой и процент сходства"))),
        LookScreen("page", "Разбор страницы", listOf(LookVar("Разбор", "Разбор под вкладками"), LookVar("Поля", "Пояснения на полях рядом со строкой"), LookVar("Подсказки", "Слова подчёркнуты в тексте, тап — облачко"))),
    )
    fun screen(key: String) = SCREENS.first { it.key == key }

    private val state = MutableStateFlow<Map<String, Int>>(emptyMap())
    @Volatile private var loaded = false
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("ai_looks", 0)
    fun flow(ctx: Context): StateFlow<Map<String, Int>> {
        if (!loaded) synchronized(this) {
            if (!loaded) {
                val o = runCatching { JSONObject(prefs(ctx).getString("v", "{}") ?: "{}") }.getOrDefault(JSONObject())
                state.value = SCREENS.associate { it.key to o.optInt(it.key, 0).coerceIn(0, it.vars.size - 1) }
                loaded = true
            }
        }
        return state
    }
    fun set(ctx: Context, key: String, i: Int) {
        flow(ctx)
        state.value = state.value + (key to i)
        prefs(ctx).edit().putString("v", JSONObject(state.value as Map<*, *>).toString()).apply()
    }
    fun reset(ctx: Context) {
        state.value = SCREENS.associate { it.key to 0 }
        prefs(ctx).edit().remove("v").apply()
    }
}

/** The look chosen for an AI screen. */
@Composable
fun rememberLook(key: String): Int {
    val ctx = LocalContext.current
    val m by remember { AiLooks.flow(ctx) }.collectAsState()
    return (m[key] ?: 0).coerceIn(0, AiLooks.screen(key).vars.size - 1)
}

/** Opens «Вид ИИ-разбора» for a book (set by the navigation host). */
val LocalOpenLooks = staticCompositionLocalOf<((String?) -> Unit)?> { null }

/** A screen drawn small: laid out at phone width, scaled down, untouchable. */
@Composable
fun MiniPreview(width: Dp = 118.dp, height: Dp = 212.dp, fullWidth: Dp = 392.dp, content: @Composable () -> Unit) {
    val scale = width / fullWidth
    Box(Modifier.size(width, height).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surface).clipToBounds()) {
        Box(Modifier.wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(fullWidth, height / scale)
            .graphicsLayer { scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f) }) {
            @OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
            CompositionLocalProvider(LocalShared provides null, LocalNavAnim provides null) {
                Surface(color = MaterialTheme.colorScheme.surface) { Column(Modifier.fillMaxSize()) { content() } }
            }
        }
        // the preview only shows: taps go to the card around it
        Box(Modifier.matchParentSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent().changes.forEach { } } } })
    }
}

/** Live previews of the looks, for the screens drawn from what the AI read. */
@Composable
fun LookPreview(key: String, look: Int, bc: BookCtx) {
    val intel = bc.intel
    val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
    val noTool: (String, String?) -> Unit = { _, _ -> }
    when (key) {
        "map" -> if (intel.people.isNotEmpty()) PeopleLookBody(look, bc.entry.id, intel, last, null, {}, {}, noTool) else EmptyPreview()
        "time" -> if (intel.events.isNotEmpty() && look > 0) TimelineLookBody(look, intel, intel.visibleEvents().filter { it.unit <= last }) {} else TimelinePreviewList(intel, last)
        "recap" -> if (intel.recaps.isNotEmpty()) RecapLookBody(look, intel, (0..last).filter { intel.recaps[it] != null }, 1, false, {}, noTool) else EmptyPreview()
        "ref" -> if (intel.entries.isNotEmpty()) ReferenceLookBody(look, intel, intel.entries.values.sortedBy { it.name.lowercase() }, null, {}) else EmptyPreview()
        "places" -> if (intel.places.isNotEmpty() && look > 0) PlacesLookBody(look, intel, null, {}) else PlacesPreviewMap(intel)
        "themes" -> if (intel.themes.isNotEmpty()) ThemesLookBody(look, intel, last, {}, null) else EmptyPreview()
        "hub" -> HubLookPreview(look, bc)
        "plot" -> if (look > 0 && intel.recaps.isNotEmpty()) PlotLookBody(look, intel) {} else LookSchematic(key, look)
        else -> LookSchematic(key, look)
    }
}

@Composable private fun EmptyPreview() = Box(Modifier.fillMaxSize(), Alignment.Center) { Text("ИИ ещё не прочитал", color = MaterialTheme.colorScheme.onSurfaceVariant) }

/** For the screens the AI makes on request (poster, similar books, a page): a drawn hint of the layout. */
@Composable
fun LookSchematic(key: String, look: Int) {
    val sc = MaterialTheme.colorScheme
    val bar = Modifier.clip(RoundedCornerShape(10.dp)).background(sc.surfaceContainerHighest)
    Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(bar.fillMaxWidth(.6f).height(26.dp))
        when ("$key$look") {
            "plot0" -> Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(28.dp)).background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color(0xFF1D1B33), androidx.compose.ui.graphics.Color(0xFF6B3F5E)))))
            "plot1" -> repeat(3) { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) { repeat(2) { Box(bar.weight(1f).height(150.dp).border(3.dp, sc.onSurface, RoundedCornerShape(10.dp))) } } }
            "plot2" -> repeat(5) { i -> Row(verticalAlignment = Alignment.CenterVertically) { Spacer(Modifier.width((if (i % 2 == 0) 20 else 160).dp)); Box(Modifier.size(40.dp).clip(CircleShape).background(sc.primary)); Box(bar.padding(start = 10.dp).width(150.dp).height(60.dp)) } }
            "similar0" -> repeat(4) { Box(bar.fillMaxWidth().height(120.dp)) }
            "similar1" -> Row(Modifier.fillMaxWidth().height(260.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                listOf(0xFF6D4C41, 0xFF1F4E79, 0xFF8E2430, 0xFFA1742A, 0xFF2E3B4E, 0xFF3E6B48).forEachIndexed { i, c -> Box(Modifier.width((40 + i % 3 * 8).dp).fillMaxHeight(.7f + .05f * (i % 4)).clip(RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Color(c))) }
            }
            "similar2" -> repeat(4) { Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(64.dp).clip(CircleShape).border(8.dp, sc.primary, CircleShape)); Box(bar.padding(start = 12.dp).weight(1f).height(80.dp)) } }
            "page0" -> { Row { repeat(4) { Box(bar.padding(end = 8.dp).weight(1f).height(30.dp)) } }; repeat(6) { Box(bar.fillMaxWidth().height(18.dp)) } }
            "page1" -> repeat(7) { Row { Box(bar.weight(.62f).height(46.dp)); Spacer(Modifier.width(10.dp)); Box(Modifier.weight(.38f).height(46.dp).clip(RoundedCornerShape(6.dp)).background(sc.tertiaryContainer)) } }
            else -> repeat(8) { i -> Box(bar.fillMaxWidth().height(20.dp).border(if (i % 3 == 1) 2.dp else 0.dp, sc.primary, RoundedCornerShape(10.dp))) }
        }
    }
}

/** A row of the looks of one screen, each a card with a preview and its name; tap picks it. */
@Composable
fun LookPicker(key: String, bc: BookCtx?, onPicked: () -> Unit = {}) {
    val ctx = LocalContext.current
    val cur = rememberLook(key)
    val s = AiLooks.screen(key)
    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
        itemsIndexed(s.vars) { i, v ->
            val on = i == cur
            Column(Modifier.width(130.dp).clip(RoundedCornerShape(20.dp)).clickable { AiLooks.set(ctx, key, i); onPicked() }) {
                Box(Modifier.border(BorderStroke(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), RoundedCornerShape(18.dp)).padding(5.dp)) {
                    MiniPreview { if (bc != null) LookPreview(key, i, bc) else LookSchematic(key, i) }
                    if (on) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(26.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), Alignment.Center) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                    }
                }
                Text(v.name, Modifier.padding(top = 6.dp, start = 4.dp), fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (i == 0) "как было" else v.about, Modifier.padding(start = 4.dp, bottom = 4.dp), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** The palette on a screen: its looks right here, and the way to all of them. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LookSheet(key: String, bookId: String?, onDismiss: () -> Unit) {
    val bc = bookId?.let { rememberBookCtx(it) }
    val all = LocalOpenLooks.current
    io.github.galis228.materialereader.ui.XSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(bottom = 20.dp).navigationBarsPadding()) {
            Text("Вид экрана «${AiLooks.screen(key).title}»", Modifier.padding(horizontal = 20.dp), style = MaterialTheme.typography.titleLarge)
            Text("Можно поменять и в настройках вида", Modifier.padding(start = 20.dp, bottom = 12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            LookPicker(key, bc, onDismiss)
            if (all != null) TextButton(onClick = { onDismiss(); all(bookId) }, Modifier.padding(start = 12.dp, top = 8.dp)) {
                Icon(Icons.Rounded.Settings, null, Modifier.size(18.dp)); Text("  Все настройки вида")
            }
        }
    }
}

/** The palette button for a screen's top bar. */
@Composable
fun LookButton(key: String, bookId: String?) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Rounded.Palette, "Вид экрана") }
    if (open) LookSheet(key, bookId) { open = false }
}

/**
 * «Вид ИИ-разбора»: all AI screens with their looks; the previews are drawn from [bookId]'s data
 * (or the last book the AI read when there's none).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiLooksScreen(bookId: String?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val books by remember { Library.get(ctx) }.books.collectAsState()
    val id = bookId?.takeIf { it.isNotBlank() } ?: remember(books) {
        val dir = java.io.File(ctx.filesDir, "intel")
        books.sortedByDescending { it.lastOpenedAt }.firstOrNull { java.io.File(dir, "${it.id}.json").exists() }?.id
    }
    val bc = id?.let { rememberBookCtx(it) }
    var confirm by remember { mutableStateOf(false) }
    Scaffold(topBar = {
        TopAppBar(title = { Column { Text("Вид ИИ-разбора"); Text(bc?.let { "превью по «${it.entry.title}»" } ?: "как выглядит каждый экран", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) } },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
            actions = { TextButton(onClick = { confirm = true }) { Text("Сбросить") } })
    }) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(bottom = 32.dp)) {
            item { Text("Выбери, как выглядит каждый экран. Выбор действует для всех книг; на самом экране его можно сменить кнопкой с палитрой.",
                Modifier.padding(16.dp, 4.dp, 16.dp, 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            items(AiLooks.SCREENS, key = { it.key }) { s ->
                val cur = rememberLook(s.key)
                Column(Modifier.padding(top = 14.dp)) {
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.Bottom) {
                        Text(s.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        Text(s.vars[cur].name, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    Spacer(Modifier.height(8.dp))
                    LookPicker(s.key, bc)
                }
            }
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("Вернуть всё как было?") },
        text = { Text("Все экраны снова будут выглядеть как раньше.") },
        confirmButton = { TextButton(onClick = { AiLooks.reset(ctx); confirm = false }) { Text("Вернуть") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } })
}
