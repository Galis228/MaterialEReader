@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui

import android.app.Activity
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.automirrored.rounded.Article
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.FormatListBulleted
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.data.Ambient
import io.github.galis228.materialereader.data.PageAnim
import io.github.galis228.materialereader.data.ReadMode
import io.github.galis228.materialereader.data.ReaderSettings
import io.github.galis228.materialereader.data.ReaderTheme
import kotlin.math.roundToInt

/*
 * The menu inside a book: a shade at the top, like the Pixel quick settings (the book, brightness, the place in the
 * book and quick tiles that open their settings right inside it), and a floating capsule at the bottom
 * (contents, text, AI, more) whose buttons open small cards above it. The page stays visible around them.
 */

/** A group of reader settings, shown inside the shade or in a card over the capsule. */
enum class RPane(val title: String, val icon: ImageVector) {
    TEXT("Текст и вид", Icons.Rounded.TextFields),
    LIGHT("Свет", Icons.Rounded.LightMode),
    PAGE("Страница", Icons.AutoMirrored.Rounded.Article),
    RULER("Линейка", Icons.Rounded.Straighten),
    AUTO("Автолистание", Icons.Rounded.PlayArrow),
    SLEEP("Сон", Icons.Rounded.Bedtime),
    SOUND("Звук и отклик", Icons.AutoMirrored.Rounded.VolumeUp),
    TRANSLATE("Перевод", Icons.Rounded.Translate),
    CONTROL("Управление", Icons.Rounded.Tune),
}

/** What the panes can start or stop beyond the settings themselves. */
class MenuActs(
    val autoOn: Boolean, val onAuto: () -> Unit,
    val sleepOn: Boolean, val onSleep: () -> Unit,
    /** «Дочитать главу»: the screen goes dark once the chapter is finished. */
    val sleepChapterOn: Boolean = false, val onSleepChapter: () -> Unit = {},
    val perBook: Boolean? = null, val onPerBook: (Boolean) -> Unit = {},
)

/** The menu follows the page: dark controls over a dark page, light over a light one. */
@Composable
fun ReaderMenuTheme(dark: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val scheme = remember(dark) {
        if (Build.VERSION.SDK_INT >= 31) (if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx))
        else if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
        CompositionLocalProvider(LocalContentColor provides scheme.onSurface, content = content)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReaderPaneContent(p: RPane, s: ReaderSettings, onChange: (ReaderSettings) -> Unit, acts: MenuActs) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (p) {
            RPane.TEXT -> {
                acts.perBook?.let { pb -> SwitchRow("Только для этой книги", pb) { acts.onPerBook(it) } }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { onChange(s.copy(fontSize = (s.fontSize - 1).coerceAtLeast(12f))) }, Modifier.size(52.dp)) { Text("А−", fontSize = 16.sp, fontWeight = FontWeight.SemiBold) }
                    Text("${s.fontSize.roundToInt()}", Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
                    FilledTonalIconButton(onClick = { onChange(s.copy(fontSize = (s.fontSize + 1).coerceAtMost(40f))) }, Modifier.size(52.dp)) { Text("А+", fontSize = 20.sp, fontWeight = FontWeight.SemiBold) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (t in ReaderTheme.entries) {
                        val pc = pageColors(t, MaterialTheme.colorScheme)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Box(
                                Modifier.size(42.dp).clip(CircleShape).background(pc.bg)
                                    .border(BorderStroke(if (s.theme == t) 3.dp else 1.dp, if (s.theme == t) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant), CircleShape)
                                    .clickable(role = Role.RadioButton) { onChange(s.copy(theme = t)) },
                                contentAlignment = Alignment.Center,
                            ) { if (s.theme == t) Icon(Icons.Rounded.Check, null, tint = pc.text) else Text("Аа", color = pc.text, fontSize = 12.sp) }
                            Text(t.label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                Text("Шрифт", style = MaterialTheme.typography.titleSmall)
                FontPicker(s, onChange)
                Text("Цвет текста", style = MaterialTheme.typography.titleSmall)
                ColorRow(TextPalette, s.textColor) { onChange(s.copy(textColor = it)) }
                Text("Цвет фона", style = MaterialTheme.typography.titleSmall)
                ColorRow(BgPalette, s.bgColor) { onChange(s.copy(bgColor = it)) }
                Text("Цвет сносок", style = MaterialTheme.typography.titleSmall)
                ColorRow(NotePalette, s.noteColor) { onChange(s.copy(noteColor = it)) }
            }
            RPane.LIGHT -> {
                SwitchRow("Свайп по краю: слева — яркость, справа — тёплый фильтр", s.edgeSwipe) { onChange(s.copy(edgeSwipe = it)) }
                SwitchRow("Яркость как в системе", s.brightness < 0f) { onChange(s.copy(brightness = if (it) -1f else 0.5f)) }
                if (s.brightness >= 0f) LabeledSlider("Яркость", s.brightness, 0.01f..1f, { "${(it * 100).roundToInt()}%" }) { onChange(s.copy(brightness = it)) }
                LabeledSlider("Тёплый фильтр", s.warmth, 0f..1f, { if (it < 0.01f) "выкл" else "${(it * 100).roundToInt()}%" }) { onChange(s.copy(warmth = it)) }
                SwitchRow("Не гасить экран", s.keepScreenOn) { onChange(s.copy(keepScreenOn = it)) }
                SwitchRow("Ночная тема по расписанию", s.autoNight) { onChange(s.copy(autoNight = it)) }
                    SwitchRow("Ночная тема, когда вокруг темно (датчик света)", s.nightByLight) { onChange(s.copy(nightByLight = it)) }
                if (s.autoNight) Column {
                    Text("С %02d:00 до %02d:00".format(s.nightFrom, s.nightTo), style = MaterialTheme.typography.labelLarge)
                    RangeSlider(value = s.nightTo.toFloat()..(s.nightFrom.toFloat()).coerceAtLeast(s.nightTo.toFloat()), onValueChange = { r ->
                        onChange(s.copy(nightTo = r.start.roundToIntSafe(), nightFrom = r.endInclusive.roundToIntSafe())) }, valueRange = 0f..23f, steps = 22)
                    Text("Утро — левая точка, вечер — правая", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            RPane.PAGE -> {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ReadMode.entries.forEachIndexed { i, m ->
                        SegmentedButton(selected = s.mode == m, onClick = { onChange(s.copy(mode = m)) }, shape = SegmentedButtonDefaults.itemShape(i, ReadMode.entries.size)) { Text(m.label) }
                    }
                }
                if (s.mode == ReadMode.PAGES) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PageAnim.entries.forEach { a -> FilterChip(selected = s.anim == a, onClick = { onChange(s.copy(anim = a)) }, label = { Text(a.label) }) }
                }
                LabeledSlider("Межстрочный интервал", s.lineHeight, 1.1f..2.2f, { "%.2f".format(it) }) { onChange(s.copy(lineHeight = (it * 20).roundToInt() / 20f)) }
                LabeledSlider("Межбуквенный интервал", s.letterSpacing, 0f..0.12f, { if (it < 0.005f) "обычный" else "+%.2f em".format(it) }) { onChange(s.copy(letterSpacing = (it * 100).roundToInt() / 100f)) }
                LabeledSlider("Поля", s.margin, 8f..48f, { "${it.roundToInt()} dp" }) { onChange(s.copy(margin = it.roundToInt().toFloat())) }
                SwitchRow("Выравнивание по ширине", s.justify) { onChange(s.copy(justify = it)) }
                SwitchRow("Перенос слов", s.hyphenate) { onChange(s.copy(hyphenate = it)) }
                SwitchRow("Бионическое чтение (начала слов жирным)", s.bionic) { onChange(s.copy(bionic = it)) }
                SwitchRow("Буквица в начале главы", s.dropCap) { onChange(s.copy(dropCap = it)) }
                SwitchRow("Висячие кавычки в начале абзаца", s.hangPunct) { onChange(s.copy(hangPunct = it)) }
                SwitchRow("Фокус на абзаце: остальной текст бледнее", s.focusPara) { onChange(s.copy(focusPara = it)) }
                SwitchRow("Показывать, где я остановился", s.resumeMark) { onChange(s.copy(resumeMark = it)) }
                Text("Украшение под заголовком главы", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    io.github.galis228.materialereader.data.ChapterDecor.entries.forEach { d -> FilterChip(selected = s.chapterDecor == d, onClick = { onChange(s.copy(chapterDecor = d)) }, label = { Text(d.label) }) }
                }
                SwitchRow("Без спойлеров: скрыть следующие главы и число страниц", s.noSpoilers) { onChange(s.copy(noSpoilers = it)) }
                if (s.mode == ReadMode.PAGES) SwitchRow("Разворот в альбомной ориентации", s.twoPages) { onChange(s.copy(twoPages = it)) }
            }
            RPane.RULER -> {
                val ruler = RulerCfg.of(s.ruler)
                SwitchRow("Линейка для чтения", ruler.on) { onChange(s.copy(ruler = ruler.copy(on = it).json())) }
                if (ruler.on) RulerEditor(ruler, isSystemInDarkTheme()) { onChange(s.copy(ruler = it.copy(on = true).json())) }
                else Text("Полоса поверх строк, которые читаешь: тяни её за саму полосу, ставь двойным тапом на строку, двигай кнопками громкости.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RPane.AUTO -> {
                Button(onClick = acts.onAuto, Modifier.fillMaxWidth()) {
                    Icon(if (acts.autoOn) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null)
                    Text(if (acts.autoOn) "  Остановить" else "  Начать")
                }
                LabeledSlider("Скорость", s.autoScrollLpm, 4f..60f, { "${it.roundToInt()} строк/мин" }) { onChange(s.copy(autoScrollLpm = it.roundToInt().toFloat())) }
                Text(if (s.mode == ReadMode.SCROLL) "Текст плавно едет вверх. Тап по странице — пауза." else "Страницы перелистываются сами в этом темпе. Тап по странице — пауза.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RPane.SLEEP -> {
                Button(onClick = acts.onSleep, Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Bedtime, null)
                    Text(if (acts.sleepOn) "  Отменить таймер" else "  Начать: ${s.bedtimeMinutes} мин")
                }
                if (!acts.sleepOn) OutlinedButton(onClick = acts.onSleepChapter, Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Rounded.MenuBook, null)
                    Text("  Дочитать главу и уснуть")
                }
                LabeledSlider("Таймер «перед сном»", s.bedtimeMinutes.toFloat(), 5f..60f, { "${it.roundToInt()} мин" }) { onChange(s.copy(bedtimeMinutes = (it / 5).roundToInt() * 5)) }
                Text("Экран понемногу теплеет и гаснет, место в книге сохраняется.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RPane.SOUND -> {
                Text("Фоновый звук", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Ambient.entries.forEach { a -> FilterChip(selected = s.ambient == a, onClick = { onChange(s.copy(ambient = a)) }, label = { Text(a.label) }) }
                }
                if (s.ambient != Ambient.NONE) LabeledSlider("Громкость", s.ambientVolume, 0.05f..1f, { "${(it * 100).roundToInt()}%" }) { onChange(s.copy(ambientVolume = it)) }
                SwitchRow("Вибрация при перелистывании", s.turnHaptic) { onChange(s.copy(turnHaptic = it)) }
                SwitchRow("Шелест страницы", s.turnSound) { onChange(s.copy(turnSound = it)) }
            }
            RPane.TRANSLATE -> {
                if (s.mode == ReadMode.SCROLL) SwitchRow("Перевод под абзацами", s.bilingual) { onChange(s.copy(bilingual = it)) }
                else {
                    Text("Перевод под абзацами работает в режиме прокрутки.", style = MaterialTheme.typography.bodyMedium)
                    FilledTonalButton(onClick = { onChange(s.copy(mode = ReadMode.SCROLL, bilingual = true)) }) { Text("Включить прокрутку и перевод") }
                }
                Text("Чтобы перевести слово или фразу, выдели их долгим нажатием.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            RPane.CONTROL -> {
                SwitchRow("Листать тапом по краям", s.tapToTurn) { onChange(s.copy(tapToTurn = it)) }
                SwitchRow("Листать кнопками громкости", s.volumeKeys) { onChange(s.copy(volumeKeys = it)) }
                SwitchRow("Одной рукой: тап в любом месте — дальше, у левого края — назад", s.oneHand) { onChange(s.copy(oneHand = it)) }
                if (!s.oneHand) {
                    Text("Зоны тапов", style = MaterialTheme.typography.titleSmall)
                    TapZonesEditor(s.tapZones) { onChange(s.copy(tapZones = it)) }
                }
                ActionRow("Двойной тап", s.doubleTap) { onChange(s.copy(doubleTap = it)) }
                ActionRow("Два пальца вверх", s.twoFingerUp) { onChange(s.copy(twoFingerUp = it)) }
                ActionRow("Два пальца вниз", s.twoFingerDown) { onChange(s.copy(twoFingerDown = it)) }
                Text("Щипок двумя пальцами меняет размер шрифта. Когда включена линейка, двойной тап ставит её на строку.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A quick tile of the shade: tap switches it, the arrow opens its settings. */
private class QTile(val pane: RPane?, val title: String, val icon: ImageVector, val on: Boolean, val sub: String, val toggle: () -> Unit)

@Composable
fun ReaderShade(
    title: String, info: String, marked: Boolean, s: ReaderSettings, onChange: (ReaderSettings) -> Unit,
    ctl: ReaderController, hideTotal: Boolean, acts: MenuActs,
    canBack: Boolean, canForward: Boolean, onHistBack: () -> Unit, onHistForward: () -> Unit, onBeforeSlider: () -> Unit,
    expanded: Boolean, onExpanded: (Boolean) -> Unit, pane: RPane?, onPane: (RPane?) -> Unit,
    onBack: () -> Unit, onSearch: () -> Unit, onBookmark: () -> Unit,
) {
    val sc = MaterialTheme.colorScheme
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.78f).dp
    val ruler = RulerCfg.of(s.ruler)
    val tiles = listOf(
        QTile(RPane.RULER, "Линейка", Icons.Rounded.Straighten, ruler.on, if (ruler.on) ruler.style.title else "Выкл") { onChange(s.copy(ruler = ruler.copy(on = !ruler.on).json())) },
        QTile(RPane.AUTO, "Автолистание", Icons.Rounded.PlayArrow, acts.autoOn, if (acts.autoOn) "Идёт · ${s.autoScrollLpm.roundToInt()} стр/мин" else "Выкл", acts.onAuto),
        QTile(RPane.SLEEP, "Сон", Icons.Rounded.Bedtime, acts.sleepOn, if (acts.sleepChapterOn) "До конца главы" else if (acts.sleepOn) "Таймер идёт" else "${s.bedtimeMinutes} мин") { acts.onSleep() },
        QTile(RPane.SOUND, "Фоновый звук", Icons.AutoMirrored.Rounded.VolumeUp, s.ambient != Ambient.NONE, s.ambient.label) {
            onChange(s.copy(ambient = if (s.ambient == Ambient.NONE) Ambient.RAIN else Ambient.NONE))
        },
        QTile(RPane.TRANSLATE, "Перевод", Icons.Rounded.Translate, s.bilingual && s.mode == ReadMode.SCROLL, if (s.bilingual && s.mode == ReadMode.SCROLL) "Под абзацами" else "Выкл") {
            if (s.mode == ReadMode.SCROLL) onChange(s.copy(bilingual = !s.bilingual)) else onPane(RPane.TRANSLATE)
        },
        QTile(null, "Не гасить", Icons.Rounded.Visibility, s.keepScreenOn, if (s.keepScreenOn) "Вкл" else "Выкл") { onChange(s.copy(keepScreenOn = !s.keepScreenOn)) },
    )
    Surface(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp).heightIn(max = maxH),
        shape = RoundedCornerShape(30.dp), color = sc.surfaceContainer, shadowElevation = 8.dp,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = onBack, Modifier.semantics { contentDescription = "Назад к библиотеке" }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(info, fontSize = 12.sp, color = sc.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FilledTonalIconButton(onClick = onSearch, Modifier.semantics { contentDescription = "Поиск по книге" }) { Icon(Icons.Rounded.Search, null) }
                FilledTonalIconButton(onClick = onBookmark, Modifier.semantics { contentDescription = if (marked) "Убрать закладку" else "Добавить закладку" }) {
                    Icon(if (marked) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, tint = if (marked) sc.primary else LocalContentColor.current)
                }
            }
            Spacer(Modifier.height(10.dp))
            BrightnessPill(s, onChange)
            AnimatedContent(pane to expanded, label = "shade", transitionSpec = { fadeIn() togetherWith fadeOut() }) { (pn, ex) ->
                when {
                    pn != null -> Surface(Modifier.fillMaxWidth().padding(top = 10.dp), shape = RoundedCornerShape(24.dp), color = sc.surfaceContainerHigh) {
                        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(pn.icon, null, Modifier.size(20.dp), tint = sc.primary)
                                Text("  " + pn.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = { onPane(null) }) { Text("Готово") }
                            }
                            Box(Modifier.padding(end = 8.dp)) { ReaderPaneContent(pn, s, onChange, acts) }
                        }
                    }
                    ex -> Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        tiles.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { t -> QuickTile(t, Modifier.weight(1f)) { onPane(it) } } }
                        }
                    }
                    else -> Spacer(Modifier.height(0.dp))
                }
            }
            // where you are in the book, and back and forth through jumps
            var dragging by remember { mutableStateOf(false) }
            var dragValue by remember { mutableFloatStateOf(0f) }
            val value = if (dragging) dragValue else ctl.sliderValue
            val label = if (dragging) "${(value / ctl.sliderMax.coerceAtLeast(1f) * 100).roundToInt()}%" else ctl.pageLabel
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canBack) IconButton(onClick = onHistBack, Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.Undo, "Назад по переходам", Modifier.size(20.dp)) }
                Text(if (hideTotal && !dragging) label.substringBefore(" из ") else label, fontSize = 12.sp, color = sc.onSurfaceVariant, maxLines = 1,
                    modifier = Modifier.widthIn(max = 96.dp))
                Box(Modifier.weight(1f).padding(horizontal = 6.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxWidth().height(10.dp).padding(horizontal = 10.dp)) {
                        if (ctl.ticks.size in 1..80) for (t in ctl.ticks) {
                            val x = size.width * t
                            drawLine(sc.onSurfaceVariant.copy(alpha = 0.5f), Offset(x, 0f), Offset(x, size.height), strokeWidth = 2f)
                        }
                    }
                    Slider(
                        value = value.coerceIn(0f, ctl.sliderMax.coerceAtLeast(0f)), valueRange = 0f..ctl.sliderMax.coerceAtLeast(0.001f),
                        onValueChange = { dragging = true; dragValue = it },
                        onValueChangeFinished = { onBeforeSlider(); ctl.jumpToSlider(dragValue); dragging = false },
                    )
                }
                if (canForward) IconButton(onClick = onHistForward, Modifier.size(36.dp)) { Icon(Icons.AutoMirrored.Rounded.Redo, "Вперёд по переходам", Modifier.size(20.dp)) }
                val rot by animateFloatAsState(if (expanded || pane != null) 180f else 0f, label = "chev")
                IconButton(onClick = { if (pane != null) onPane(null) else onExpanded(!expanded) }, Modifier.size(40.dp)) {
                    Icon(Icons.Rounded.ExpandMore, if (expanded) "Свернуть" else "Быстрые плитки", Modifier.rotate(rot))
                }
            }
        }
    }
}

@Composable
private fun QuickTile(t: QTile, modifier: Modifier, onOpen: (RPane) -> Unit) {
    val sc = MaterialTheme.colorScheme
    val bg = if (t.on) sc.primary else sc.surfaceContainerHighest
    val fg = if (t.on) sc.onPrimary else sc.onSurface
    Row(
        modifier.height(60.dp).clip(RoundedCornerShape(30.dp)).background(bg).clickable(role = Role.Switch) { t.toggle() }.padding(start = 14.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(t.icon, null, Modifier.size(22.dp), tint = fg)
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text(t.title, color = fg, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.sub, color = fg.copy(alpha = .75f), fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        t.pane?.let { p ->
            Box(Modifier.size(32.dp).clip(CircleShape).background(fg.copy(alpha = .12f)).clickable { onOpen(p) }.semantics { contentDescription = "Настройки: ${t.title}" },
                contentAlignment = Alignment.Center) { Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp), tint = fg) }
        }
    }
}

/** A wide brightness bar like in the Pixel shade: drag or tap to set it; «Авто» gives it back to the system. */
@Composable
private fun BrightnessPill(s: ReaderSettings, onChange: (ReaderSettings) -> Unit) {
    val sc = MaterialTheme.colorScheme
    val view = LocalView.current
    val auto = s.brightness < 0f
    var v by remember(s.brightness) { mutableFloatStateOf(if (auto) 0.5f else s.brightness) }
    fun live(x: Float) {
        v = x.coerceIn(0.01f, 1f)
        runCatching { val w = (view.context as Activity).window; val lp = w.attributes; lp.screenBrightness = v; w.attributes = lp }
    }
    val cs by rememberUpdatedState(s)
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(sc.surfaceContainerHighest)
            .pointerInput(Unit) { detectTapGestures { o -> live(o.x / size.width); onChange(cs.copy(brightness = v)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { onChange(cs.copy(brightness = v)) }) { ch, _ -> ch.consume(); live(ch.position.x / size.width) }
            }
            .semantics { contentDescription = "Яркость" },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(if (auto) 0f else v.coerceIn(0.12f, 1f)).clip(RoundedCornerShape(24.dp)).background(sc.primary))
        Icon(Icons.Rounded.LightMode, null, Modifier.align(Alignment.CenterStart).padding(start = 14.dp).size(22.dp), tint = if (auto) sc.onSurfaceVariant else sc.onPrimary)
        Surface(onClick = { onChange(s.copy(brightness = if (auto) 0.5f else -1f)) }, Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
            shape = RoundedCornerShape(18.dp), color = if (auto) sc.primary else sc.surfaceContainerHigh) {
            Text("Авто", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), fontSize = 13.sp, color = if (auto) sc.onPrimary else sc.onSurface)
        }
    }
}

/** The floating capsule at the bottom and the card it opens above itself. */
@Composable
fun ReaderCapsule(
    s: ReaderSettings, onChange: (ReaderSettings) -> Unit, acts: MenuActs, dark: Boolean,
    card: RPane?, onCard: (RPane?) -> Unit, more: Boolean, onMore: (Boolean) -> Unit,
    onToc: () -> Unit, onAi: () -> Unit, onSearch: () -> Unit, onNight: () -> Unit,
) {
    val sc = MaterialTheme.colorScheme
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.52f).dp
    Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        AnimatedContent(card to more, label = "card", transitionSpec = {
            (fadeIn() + expandVertically(expandFrom = Alignment.Bottom)) togetherWith (fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom))
        }) { (c, m) ->
            when {
                c != null -> Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp).heightIn(max = maxH),
                    shape = RoundedCornerShape(28.dp), color = sc.surfaceContainer, shadowElevation = 10.dp) {
                    Column(Modifier.padding(start = 18.dp, end = 10.dp, top = 6.dp, bottom = 14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = { onCard(null) }) { Icon(Icons.Rounded.Close, "Закрыть") }
                        }
                        Box(Modifier.verticalScroll(rememberScrollState()).padding(end = 8.dp)) { ReaderPaneContent(c, s, onChange, acts) }
                    }
                }
                m -> Surface(Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(bottom = 10.dp),
                    shape = RoundedCornerShape(28.dp), color = sc.surfaceContainer, shadowElevation = 10.dp) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                        listOf(RPane.LIGHT, RPane.PAGE, RPane.CONTROL).forEach { p -> MoreItem(p.title.substringBefore(' '), p.icon, Modifier.weight(1f)) { onMore(false); onCard(p) } }
                        MoreItem("Поиск", Icons.Rounded.Search, Modifier.weight(1f)) { onMore(false); onSearch() }
                    }
                }
                else -> Spacer(Modifier.height(0.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(shape = RoundedCornerShape(32.dp), color = sc.surfaceContainer, shadowElevation = 8.dp) {
                Row(Modifier.padding(6.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    CapsuleButton(Icons.AutoMirrored.Rounded.FormatListBulleted, "Оглавление", false, onToc)
                    CapsuleButton(Icons.Rounded.TextFields, "Текст и вид", card == RPane.TEXT) { onMore(false); onCard(if (card == RPane.TEXT) null else RPane.TEXT) }
                    CapsuleButton(Icons.Rounded.AutoAwesome, "ИИ", false, onAi)
                    CapsuleButton(Icons.Rounded.MoreHoriz, "Ещё", more || card in listOf(RPane.LIGHT, RPane.PAGE, RPane.CONTROL)) { onCard(null); onMore(!more) }
                }
            }
            Surface(onClick = onNight, shape = RoundedCornerShape(20.dp), color = sc.primaryContainer, contentColor = sc.onPrimaryContainer, shadowElevation = 8.dp,
                modifier = Modifier.size(60.dp).semantics { contentDescription = if (dark) "Светлая тема" else "Ночная тема" }) {
                Box(contentAlignment = Alignment.Center) { Icon(if (dark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, null, Modifier.size(26.dp)) }
            }
        }
    }
}

@Composable
private fun CapsuleButton(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val sc = MaterialTheme.colorScheme
    Box(Modifier.size(48.dp).clip(CircleShape).background(if (on) sc.secondaryContainer else Color.Transparent).clickable(onClick = onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = if (on) sc.onSecondaryContainer else sc.onSurface)
    }
}

@Composable
private fun MoreItem(label: String, icon: ImageVector, modifier: Modifier, onClick: () -> Unit) {
    val sc = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(50.dp).clip(RoundedCornerShape(16.dp)).background(sc.surfaceContainerHighest), contentAlignment = Alignment.Center) { Icon(icon, null) }
        Text(label, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp), maxLines = 1)
    }
}
