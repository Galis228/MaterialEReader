package io.github.galis228.materialereader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.LibraryBooks
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.data.ReaderFont
import io.github.galis228.materialereader.data.ReaderTheme

/*
 * «Что умеет приложение»: every feature by topic, each with a small live example and where to find it.
 * The examples are drawn here (no books needed); their text is written for this screen, not taken from books.
 */

/** One thing the app can do. [where] is the way to it; [since] marks recent features with their version. */
class Feature(val title: String, val text: String, val where: String, val icon: ImageVector, val since: String? = null, val demo: (@Composable () -> Unit)? = null)

/** A topic: a coloured tile on the first screen, its features inside. */
class FeatureGroup(val key: String, val title: String, val subtitle: String, val icon: ImageVector, val hue: Long, val features: List<Feature>)

private const val SAMPLE = "Утро выдалось тихим. Над рекой стоял туман, и лодки у причала казались нарисованными. Где-то вдали звонил колокол."

object Features {
    val groups: List<FeatureGroup> = listOf(
        FeatureGroup("read", "Чтение", "Страницы, шрифты, темы, линейка, фокус", Icons.AutoMirrored.Rounded.MenuBook, 0xFF6750A4, listOf(
            Feature("Страницы или прокрутка", "Листай страницами с анимацией — сдвиг, наложение, затухание, рулон — или читай сплошной лентой. В альбомной ориентации — разворот из двух страниц.",
                "Книга → Текст и вид → Страница", Icons.AutoMirrored.Rounded.MenuBook, demo = { DemoPages() }),
            Feature("Шрифты", "Восемь встроенных шрифтов с кириллицей: Literata, PT Serif, Lora, EB Garamond, PT Sans, Fira Sans, Andika, Golos Text и OpenDyslexic для тех, кому трудно читать. Можно загрузить свой TTF или OTF.",
                "Книга → Текст и вид → Шрифт", Icons.Rounded.FormatSize, demo = { DemoFonts() }),
            Feature("Темы страницы", "«Бумага», светлая, тёмная, «Ночь OLED» и Material You; свой цвет текста, фона и сносок. Настройки можно сохранить только для одной книги.",
                "Книга → Текст и вид", Icons.Rounded.Palette, demo = { DemoThemes() }),
            Feature("Межбуквенный интервал и висячие кавычки", "Буквы можно чуть раздвинуть — так легче читать мелкий текст. Абзац, который начинается с кавычки, стоит ровно: кавычка выносится левее отступа.",
                "Книга → Текст и вид → Страница", Icons.Rounded.Tune, "0.19", demo = { DemoSpacing() }),
            Feature("Буквица и украшения глав", "Крупная первая буква главы и украшение под заголовком: линия, виньетка, звёздочки или точки.",
                "Книга → Текст и вид → Страница", Icons.Rounded.AutoAwesome, "0.19", demo = { DemoChapter() }),
            Feature("Бионическое чтение", "Начала слов выделены жирным: глаз цепляется за них и скользит по строке быстрее.",
                "Книга → Текст и вид → Страница", Icons.Rounded.Bolt, demo = { DemoBionic() }),
            Feature("Линейка для чтения", "Полоса над строками, которые читаешь, остальное приглушено. Тяни за полосу, ставь двойным тапом, двигай кнопками громкости. Семь видов и свои стили.",
                "Книга → шторка → Линейка", Icons.Rounded.Straighten, demo = { DemoRuler() }),
            Feature("Фокус на абзаце", "Абзац, который читаешь, остаётся ярким, остальной текст бледнеет. Кнопки громкости ведут по абзацам, двойной тап выбирает абзац.",
                "Книга → Текст и вид → Страница", Icons.Rounded.CenterFocusStrong, "0.19", demo = { DemoFocus() }),
            Feature("Продолжение отсюда", "Открываешь книгу — строка, где ты остановился, на несколько секунд подсвечена.",
                "Включено само; выключить: Книга → Текст и вид → Страница", Icons.Rounded.Bookmark, "0.19", demo = { DemoResume() }),
            Feature("Жесты и управление", "Зоны тапов на сетке 3×3, двойной тап, свайп двумя пальцами, щипок для размера шрифта, кнопки громкости, режим «одной рукой».",
                "Книга → шторка → Управление", Icons.Rounded.TouchApp, demo = { DemoZones() }),
            Feature("Свет пальцем", "Проведи вверх-вниз по левому краю — яркость, по правому — тёплый фильтр. Тапы по краям по-прежнему листают.",
                "Книга → шторка → Свет", Icons.Rounded.WbSunny, "0.19", demo = { DemoEdges() }),
            Feature("Ночная тема сама", "По расписанию или по датчику света: в тёмной комнате страница темнеет сама.",
                "Книга → шторка → Свет", Icons.Rounded.DarkMode, "0.20"),
            Feature("Сон", "Таймер «перед сном»: экран теплеет и гаснет, место сохраняется. Или «Дочитать главу и уснуть» — экран погаснет в конце главы.",
                "Книга → шторка → Сон", Icons.Rounded.Bedtime, "0.19"),
            Feature("Атмосфера", "Тихий фоновый звук — дождь, камин, море, ветер; мягкая вибрация и шелест при перелистывании; автолистание в своём темпе.",
                "Книга → шторка → Звук и отклик", Icons.Rounded.Waves),
        )),
        FeatureGroup("words", "Цитаты и слова", "Выделения, перевод, сноски, карточки", Icons.Rounded.FormatQuote, 0xFF00796B, listOf(
            Feature("Выделение на странице", "Долгое нажатие выделяет слово, ручки растягивают выделение. Четыре цвета, заметка, копирование, «Поделиться».",
                "Книга → долгое нажатие на слово", Icons.Rounded.FormatQuote, demo = { DemoHighlights() }),
            Feature("Перевод и значение", "Перевод прямо на телефоне, без интернета: язык определяется сам. «Значение» — ИИ объясняет слово в этом предложении и даёт синонимы.",
                "Книга → выделение → Перевести / Значение", Icons.Rounded.Translate, demo = { DemoTranslate() }),
            Feature("Сноски облачком", "Сноска открывается рядом со значком, не уводя со страницы. Непонятную сноску объяснит ИИ.",
                "Книга → тап по значку сноски", Icons.Rounded.Lightbulb, demo = { DemoFootnote() }),
            Feature("Словарь и карточки", "Слова из выделений и иностранные слова из сносок собираются во вкладке «Слова» — с переводом, предложением из книги и повторением по интервалам.",
                "Вкладка «Слова»", Icons.Rounded.School),
            Feature("Все цитаты вместе", "Цитаты всех книг на одном экране, поиск по ним и экспорт в Markdown.",
                "Книга → Оглавление → Цитаты; ИИ → Мои цитаты", Icons.Rounded.Collections),
        )),
        FeatureGroup("ai", "ИИ-разбор", "Персонажи, хронология, карты", Icons.Rounded.Psychology, 0xFF7D5260, listOf(
            Feature("ИИ читает вместе с тобой", "Разбор идёт по частям книги и никогда не показывает то, что дальше твоего места. Работает в фоне, даже если приложение свёрнуто.",
                "Книга → ИИ → ИИ читает со мной", Icons.Rounded.Psychology, demo = { DemoNoSpoilers() }),
            Feature("Персонажи и связи", "Кто есть кто, семьи, друзья и враги. Виды: «Связи», «Досье», «Стороны», «Действующие лица», «Дорога героя».",
                "ИИ → книга → Персонажи", Icons.Rounded.Groups, demo = { DemoPeople() }),
            Feature("Хронология", "События по частям книги: лента, шкала или схема метро, где у каждого героя своя линия.",
                "ИИ → книга → Хронология", Icons.Rounded.Timeline, demo = { DemoTimeline() }),
            Feature("Карта мест", "Иллюстрированный план с булавками, путь героя, стиль карты под эпоху книги.",
                "ИИ → книга → Карта мест", Icons.Rounded.Map),
            Feature("Темы и мотивы", "Как сквозные темы звучат от части к части: графики, тепловая карта, пузыри.",
                "ИИ → книга → Темы", Icons.Rounded.Hub, demo = { DemoHeatmap() }),
            Feature("Пересказы и «что было раньше»", "Короткий пересказ каждой части; после перерыва книга сама предложит напомнить, что было.",
                "ИИ → книга → Пересказы", Icons.Rounded.Schedule),
            Feature("Справочник, сюжет, похожие книги", "Места, понятия и вещи; весь сюжет одним плакатом; шесть похожих книг с объяснением, почему.",
                "ИИ → книга", Icons.Rounded.Layers),
            Feature("Вопрос о книге", "Спроси «кто это?» или «почему он так сделал?» — ответ только по прочитанному.",
                "Книга → ИИ → Спросить", Icons.Rounded.Lightbulb),
            Feature("Серии и рассказчик", "ИИ помнит героев прошлых томов; в книгах от первого лица ведёт карточку «Рассказчик» и называет его по имени только когда книга это сделает.",
                "ИИ → книга → Серия", Icons.Rounded.Groups),
            Feature("Свои модели и лимит", "Gemini Nano на телефоне, локальные модели или облако по ключу — для каждой задачи свою. Оценка цены и месячный лимит трат.",
                "ИИ → Модели ИИ", Icons.Rounded.Savings, "0.20", demo = { DemoBudget() }),
        )),
        FeatureGroup("lib", "Библиотека", "Полки, серии, поиск, каталоги", Icons.AutoMirrored.Rounded.LibraryBooks, 0xFF1565C0, listOf(
            Feature("Книги любых форматов", "EPUB, FB2, MOBI, TXT, PDF, комиксы CBZ, CBR, CB7 и папки картинок. Автопоиск новых книг в выбранных папках.",
                "Книги → Добавить; Настройки → Библиотека", Icons.AutoMirrored.Rounded.LibraryBooks),
            Feature("Полки и серии", "Свои полки и автоматические. Перетащи книгу на книгу — получится серия; серия лежит одной стопкой в нужном порядке.",
                "Книги → долгое нажатие на книгу", Icons.Rounded.Layers, demo = { DemoStack() }),
            Feature("Умный поиск", "Поиск по книге, по всем книгам и по цитатам не различает «е» и «ё» и находит слово с опечаткой. По смыслу ищет ИИ.",
                "Книга → Поиск; Книги → Поиск по всем книгам", Icons.Rounded.Search, "0.20", demo = { DemoSearch() }),
            Feature("Каталоги бесплатных книг", "Викитека, Вікіджерела, Project Gutenberg и свои OPDS; подборки классиков, «Хочу прочитать».",
                "Книги → Каталоги книг", Icons.Rounded.CloudDownload),
            Feature("Обложки и описание", "Обложка из интернета, галереи или Google Картинок; описание, год и жанр найдутся сами.",
                "Книги → долгое нажатие → О книге", Icons.Rounded.Image),
            Feature("Отменить", "Удалил книгу, полку или выделение по ошибке — несколько секунд, чтобы вернуть всё как было.",
                "Внизу экрана после удаления", Icons.AutoMirrored.Rounded.Undo, "0.20", demo = { DemoUndo() }),
        )),
        FeatureGroup("comics", "Комиксы и PDF", "Манга, лента, по кадрам", Icons.Rounded.ViewCarousel, 0xFFE65100, listOf(
            Feature("Манга и комиксы", "Справа налево или слева направо, по кадрам, лентой-вебтуном, разворотом. Обрезка полей, контраст, следующий том сразу.",
                "Комикс → тап по центру", Icons.Rounded.ViewCarousel, demo = { DemoPanels() }),
            Feature("PDF как книга", "У PDF с текстом можно сделать текстовую копию — со шрифтами, выделением и ИИ.",
                "PDF → Читать как текст", Icons.AutoMirrored.Rounded.MenuBook),
        )),
        FeatureGroup("stats", "Статистика и достижения", "Цели, серии дней, 37 достижений", Icons.Rounded.EmojiEvents, 0xFF2E7D32, listOf(
            Feature("Цель на день", "Кольцо минут за сегодня и дни подряд с выполненной целью; виджет показывает, сколько осталось.",
                "Статистика → Цель на день", Icons.Rounded.Flag, "0.20", demo = { DemoRing() }),
            Feature("Неделя, год, история", "Минуты по дням недели, цель на год, итоги года, любимые авторы и лента чтения по дням.",
                "Вкладка «Статистика»", Icons.Rounded.BarChart, demo = { DemoWeek() }),
            Feature("Достижения с уровнями", "37 достижений, у каждого до 10 уровней — от Бронзы до Мифа. Нажми на достижение — увидишь всю лестницу.",
                "Статистика → Достижения", Icons.Rounded.EmojiEvents, "0.20", demo = { DemoLadder() }),
            Feature("Время по главам", "Сколько заняла каждая глава и какая читалась медленнее всего.",
                "Книга → Оглавление", Icons.Rounded.Schedule, "0.20"),
            Feature("Виджеты и напоминания", "«Продолжить чтение», «Дней подряд», цель года, цитата дня; напоминание почитать в своё время.",
                "Рабочий стол → Виджеты; Настройки → Чтение", Icons.Rounded.Widgets),
        )),
        FeatureGroup("data", "Данные и система", "Копии, обновления, скорость", Icons.Rounded.Backup, 0xFF455A64, listOf(
            Feature("Резервная копия", "Книги, места, цитаты, слова, статистика и разборы ИИ одним файлом; одно касание — копия на Google Диске.",
                "Настройки → Данные", Icons.Rounded.Backup),
            Feature("Автокопия", "Раз в день или в неделю библиотека сама сохраняется в выбранную папку; хранятся последние копии.",
                "Настройки → Данные → Автокопия", Icons.Rounded.Backup, "0.20"),
            Feature("Обновления", "Новая версия приходит сама с GitHub — приложение предложит обновиться.",
                "Настройки → О приложении", Icons.Rounded.SystemUpdate),
            Feature("Быстро и бережно", "Разложенные страницы сохраняются — большая книга открывается сразу; лишние файлы убираются сами.",
                "Работает само", Icons.Rounded.Speed, "0.20"),
            Feature("Простой режим", "Крупные кнопки, светлая тема и только самое нужное — для детей и пожилых.",
                "Настройки → Оформление", Icons.Rounded.TouchApp),
        )),
    )

    val all get() = groups.flatMap { g -> g.features.map { g to it } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeaturesScreen(onBack: () -> Unit) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler { if (open != null) open = null else onBack() }
    val group = Features.groups.firstOrNull { it.key == open }
    val scroll = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(group?.title ?: "Что умеет приложение") },
                navigationIcon = { IconButton(onClick = { if (open != null) open = null else onBack() }) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
                scrollBehavior = scroll,
            )
        },
    ) { pad ->
        AnimatedContent(group, label = "features", transitionSpec = {
            (fadeIn(tween(220, 60)) + slideInHorizontally { if (targetState != null) it / 8 else -it / 8 }) togetherWith fadeOut(tween(120))
        }) { g ->
            if (g == null) FeatureHome(pad, query, { query = it }) { open = it }
            else LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item { GroupHeader(g) }
                items(g.features, key = { it.title }) { FeatureCard(it, Color(g.hue)) }
            }
        }
    }
}

@Composable
private fun FeatureHome(pad: PaddingValues, query: String, onQuery: (String) -> Unit, onOpen: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val found = if (query.isBlank()) emptyList() else Features.all.filter { (g, f) -> listOf(f.title, f.text, f.where, g.title).any { foldContains(it, query) } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            // hero: what the app is, in numbers
            Surface(shape = RoundedCornerShape(28.dp), color = Color.Transparent, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.background(Brush.linearGradient(listOf(cs.primaryContainer, cs.tertiaryContainer))).padding(20.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Material eReader", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = cs.onPrimaryContainer)
                        Text("Читалка с ИИ, который читает вместе с тобой и никогда не забегает вперёд. Всё, что она умеет, — по разделам, с примерами и подсказкой, где это найти.",
                            style = MaterialTheme.typography.bodyMedium, color = cs.onPrimaryContainer)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatPill("${Features.groups.size}", "разделов"); StatPill("${Features.all.size}", "функций"); StatPill("${Features.all.count { it.second.since != null }}", "новых")
                        }
                    }
                }
            }
        }
        item {
            OutlinedTextField(query, onQuery, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(28.dp),
                placeholder = { Text("Найти функцию…") }, leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) { Icon(Icons.Rounded.Clear, "Очистить") } })
        }
        if (query.isNotBlank()) {
            if (found.isEmpty()) item { Text("Ничего не нашлось — попробуй другое слово.", color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
            items(found, key = { "f:" + it.second.title }) { (g, f) ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(g.title, style = MaterialTheme.typography.labelMedium, color = Color(g.hue))
                    FeatureCard(f, Color(g.hue))
                }
            }
            return@LazyColumn
        }
        item {
            Text("Новое в последних версиях", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(Features.all.filter { it.second.since != null }.sortedByDescending { it.second.since }, key = { "n:" + it.second.title }) { (g, f) ->
                    Surface(onClick = { onOpen(g.key) }, shape = RoundedCornerShape(20.dp), color = Color(g.hue).copy(alpha = 0.14f), modifier = Modifier.width(168.dp).height(112.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(f.icon, null, tint = Color(g.hue), modifier = Modifier.size(22.dp))
                                Spacer(Modifier.weight(1f))
                                NewBadge(f.since!!)
                            }
                            Text(f.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        item { Text("Разделы", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp)) }
        Features.groups.chunked(2).forEach { row ->
            item(key = "row:" + row.first().key) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { g -> GroupTile(g, Modifier.weight(1f)) { onOpen(g.key) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StatPill(n: String, label: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(" $label", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun NewBadge(since: String) {
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.tertiary, contentColor = MaterialTheme.colorScheme.onTertiary) {
        Text("новое · $since", Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun GroupTile(g: FeatureGroup, modifier: Modifier, onClick: () -> Unit) {
    val hue = Color(g.hue)
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = hue.copy(alpha = 0.12f), modifier = modifier.heightIn(min = 150.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(hue), contentAlignment = Alignment.Center) {
                Icon(g.icon, null, tint = Color.White)
            }
            Text(g.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(g.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${g.features.size} ${plural(g.features.size, "функция", "функции", "функций")}", style = MaterialTheme.typography.labelMedium, color = hue)
                Icon(Icons.Rounded.ChevronRight, null, tint = hue, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun plural(n: Int, one: String, few: String, many: String) =
    if (n % 10 == 1 && n % 100 != 11) one else if (n % 10 in 2..4 && n % 100 !in 12..14) few else many

@Composable
private fun GroupHeader(g: FeatureGroup) {
    val hue = Color(g.hue)
    Surface(shape = RoundedCornerShape(28.dp), color = hue, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(g.icon, null, Modifier.size(30.dp))
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(g.subtitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text("${g.features.size} ${plural(g.features.size, "функция", "функции", "функций")} · с примерами", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FeatureCard(f: Feature, hue: Color) {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(24.dp), color = cs.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(14.dp)).background(hue.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(f.icon, null, tint = hue, modifier = Modifier.size(22.dp))
                }
                Text(f.title, Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                f.since?.let { NewBadge(it) }
            }
            Text(f.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            f.demo?.let { demo ->
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surfaceContainerLowest).border(1.dp, cs.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(18.dp)).padding(14.dp)) { demo() }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Где: ", style = MaterialTheme.typography.labelMedium, color = hue, fontWeight = FontWeight.SemiBold)
                Text(f.where, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
        }
    }
}

// ---------------- examples ----------------

@Composable private fun Caption(t: String) = Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoPages() {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf("Сдвиг", "Наложение", "Рулон").forEachIndexed { i, name ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.2f)) {
                    val w = size.width / 2.2f; val h = size.height
                    drawRoundRect(cs.surfaceVariant, Offset(size.width / 2 - w * 0.9f, 0f), Size(w, h), CornerRadius(8f))
                    val shift = listOf(w * 0.55f, w * 0.25f, w * 0.1f)[i]
                    drawRoundRect(cs.primary.copy(alpha = 0.25f), Offset(size.width / 2 - w * 0.9f + shift, 0f), Size(w, h), CornerRadius(8f))
                    for (k in 0..4) drawLine(cs.onSurfaceVariant.copy(alpha = .4f), Offset(size.width / 2 - w * 0.8f + shift, h * (0.2f + k * 0.15f)), Offset(size.width / 2 - w * 0.0f + shift, h * (0.2f + k * 0.15f)), 3f)
                    if (i == 2) drawArc(cs.primary, -90f, 180f, false, Offset(size.width / 2 + shift + w * 0.05f, h * 0.1f), Size(w * 0.18f, h * 0.8f), style = Stroke(4f))
                }
                Caption(name)
            }
        }
    }
}

@Composable
private fun DemoFonts() {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(ReaderFont.LITERATA, ReaderFont.GARAMOND, ReaderFont.GOLOS, ReaderFont.DYSLEXIC).forEach { f ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Съешь же ещё этих мягких булок", Modifier.weight(1f), fontFamily = f.family(), fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Caption("  " + f.label.substringBefore(" —"))
            }
        }
    }
}

@Composable
private fun DemoThemes() {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(ReaderTheme.PAPER, ReaderTheme.LIGHT, ReaderTheme.DARK, ReaderTheme.NIGHT).forEach { t ->
            val pc = pageColors(t, cs)
            Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(pc.bg).border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp)).padding(10.dp)) {
                Text("Аа", color = pc.text, fontFamily = FontFamily.Serif, fontSize = 20.sp)
                Text(t.label, color = pc.muted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun DemoSpacing() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("«Туман над рекой», — сказал он.", fontFamily = FontFamily.Serif, fontSize = 15.sp, letterSpacing = 0.sp)
        Caption("обычно")
        Text("«Туман над рекой», — сказал он.", fontFamily = FontFamily.Serif, fontSize = 15.sp, letterSpacing = 1.2.sp)
        Caption("+0,08 em и висячая кавычка: буквы стоят по отступу")
    }
}

@Composable
private fun DemoChapter() {
    val cs = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        Text("Глава первая", fontFamily = FontFamily.Serif, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
        Text("❦", color = cs.onSurfaceVariant, fontSize = 20.sp)
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 34.sp, fontWeight = FontWeight.Bold, color = cs.primary)) { append("У") }
            append("тро выдалось тихим. Над рекой стоял туман, и лодки у причала казались нарисованными.")
        }, fontFamily = FontFamily.Serif, fontSize = 14.sp)
    }
}

@Composable
private fun DemoBionic() {
    Text(buildAnnotatedString {
        Regex("\\S+|\\s+").findAll(SAMPLE).forEach { m ->
            val w = m.value
            if (w.isBlank()) append(w) else {
                val k = if (w.length <= 3) 1 else (w.length + 1) / 2
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(w.take(k)) }; append(w.drop(k))
            }
        }
    }, fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 22.sp)
}

@Composable
private fun DemoRuler() {
    val cs = MaterialTheme.colorScheme
    Box {
        Text(SAMPLE + " " + SAMPLE, fontFamily = FontFamily.Serif, fontSize = 14.sp, lineHeight = 22.sp, color = cs.onSurface.copy(alpha = 0.45f))
        Box(Modifier.fillMaxWidth().padding(top = 22.dp).height(22.dp).clip(RoundedCornerShape(6.dp)).background(cs.primary.copy(alpha = 0.18f))
            .border(1.5.dp, cs.primary, RoundedCornerShape(6.dp)))
    }
}

@Composable
private fun DemoFocus() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Туман стоял над рекой до самого полудня.", "Лодки у причала качались и тихо стукались бортами — это абзац, который ты читаешь.", "Где-то вдали звонил колокол.")
            .forEachIndexed { i, t -> Text(t, fontFamily = FontFamily.Serif, fontSize = 14.sp, color = if (i == 1) cs.onSurface else cs.onSurface.copy(alpha = 0.3f)) }
    }
}

@Composable
private fun DemoResume() {
    val cs = MaterialTheme.colorScheme
    Column {
        Text("Туман стоял над рекой до самого полудня.", fontFamily = FontFamily.Serif, fontSize = 14.sp, color = cs.onSurface.copy(alpha = .6f))
        Surface(shape = RoundedCornerShape(10.dp), color = cs.primary, contentColor = cs.onPrimary, modifier = Modifier.padding(vertical = 4.dp)) {
            Text("Продолжение отсюда ↓", Modifier.padding(horizontal = 10.dp, vertical = 2.dp), fontSize = 12.sp)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(4.dp).height(20.dp).background(cs.primary, RoundedCornerShape(2.dp)))
            Text("  Лодки у причала качались и стукались бортами.", Modifier.background(cs.primary.copy(alpha = 0.13f)), fontFamily = FontFamily.Serif, fontSize = 14.sp)
        }
    }
}

@Composable
private fun DemoZones() {
    val cs = MaterialTheme.colorScheme
    val names = listOf("Назад", "Меню", "Дальше", "Назад", "Меню", "Дальше", "Назад", "Закладка", "Дальше")
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        names.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { n ->
                    Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(8.dp)).background(if (n == "Дальше") cs.primaryContainer else cs.surfaceVariant), contentAlignment = Alignment.Center) {
                        Text(n, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun DemoEdges() {
    val cs = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().height(96.dp)) {
        Box(Modifier.width(28.dp).fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFF424242)))), contentAlignment = Alignment.Center) { Text("☀", fontSize = 14.sp) }
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("↕", fontSize = 22.sp, color = cs.primary); Caption("слева — яркость, справа — тепло")
            }
        }
        Box(Modifier.width(28.dp).fillMaxSize().clip(RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(Color(0xFFFF8F00), Color(0xFFFFF8E1)))), contentAlignment = Alignment.Center) { Text("🔥", fontSize = 12.sp) }
    }
}

@Composable
private fun DemoHighlights() {
    val dark = MaterialTheme.colorScheme.surface.luminanceLow()
    Text(buildAnnotatedString {
        append("Над рекой стоял ")
        withStyle(SpanStyle(background = highlightTint(0, dark))) { append("туман") }
        append(", и ")
        withStyle(SpanStyle(background = highlightTint(1, dark))) { append("лодки у причала") }
        append(" казались ")
        withStyle(SpanStyle(background = highlightTint(2, dark))) { append("нарисованными") }
        append(". Вдали звонил ")
        withStyle(SpanStyle(background = highlightTint(3, dark))) { append("колокол") }
        append(".")
    }, fontFamily = FontFamily.Serif, fontSize = 15.sp, lineHeight = 24.sp)
}

private fun Color.luminanceLow() = (0.2126f * red + 0.7152f * green + 0.0722f * blue) < 0.5f

@Composable
private fun DemoTranslate() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(buildAnnotatedString { append("He looked at the "); withStyle(SpanStyle(background = cs.primary.copy(alpha = .25f))) { append("lighthouse") }; append(".") }, fontSize = 15.sp)
        Surface(shape = RoundedCornerShape(14.dp), color = cs.secondaryContainer) {
            Column(Modifier.padding(10.dp)) {
                Text("Перевод · с английского", style = MaterialTheme.typography.labelSmall, color = cs.onSecondaryContainer)
                Text("маяк", fontWeight = FontWeight.SemiBold, color = cs.onSecondaryContainer)
            }
        }
    }
}

@Composable
private fun DemoFootnote() {
    val cs = MaterialTheme.colorScheme
    Column {
        Text(buildAnnotatedString { append("Он вошёл в переднюю"); withStyle(SpanStyle(fontSize = 10.sp, color = cs.tertiary, fontWeight = FontWeight.Bold)) { append("1") }; append(" и снял шляпу.") },
            fontFamily = FontFamily.Serif, fontSize = 15.sp)
        Surface(shape = RoundedCornerShape(14.dp), color = cs.surfaceContainerHigh, shadowElevation = 3.dp, modifier = Modifier.padding(start = 40.dp, top = 6.dp)) {
            Text("1. Передняя — прихожая в старом доме.", Modifier.padding(10.dp), fontSize = 13.sp)
        }
    }
}

@Composable
private fun DemoNoSpoilers() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp))) {
            Box(Modifier.weight(0.45f).fillMaxSize().background(cs.primary))
            Box(Modifier.weight(0.55f).fillMaxSize().background(cs.surfaceVariant))
        }
        Row { Caption("ИИ знает до твоего места"); Spacer(Modifier.weight(1f)); Caption("дальше — скрыто 🔒") }
    }
}

@Composable
private fun DemoPeople() {
    val cs = MaterialTheme.colorScheme
    val hue = listOf(Color(0xFF8D6E63), Color(0xFF5C6BC0), Color(0xFF26A69A), Color(0xFFEF5350))
    Box(Modifier.fillMaxWidth().height(130.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            val pts = listOf(Offset(size.width * .15f, size.height * .2f), Offset(size.width * .85f, size.height * .25f), Offset(size.width * .2f, size.height * .85f), Offset(size.width * .8f, size.height * .82f))
            pts.forEachIndexed { i, p -> drawLine(hue[i].copy(alpha = .7f), c, p, 4f, cap = StrokeCap.Round) }
            drawCircle(cs.primary, 30f, c)
            pts.forEachIndexed { i, p -> drawCircle(hue[i], 20f, p) }
        }
        Text("Герой", Modifier.align(Alignment.Center).padding(top = 52.dp), fontSize = 11.sp)
        Text("семья", Modifier.align(Alignment.TopStart).padding(start = 4.dp, top = 40.dp), fontSize = 10.sp, color = cs.onSurfaceVariant)
        Text("друг", Modifier.align(Alignment.TopEnd).padding(end = 4.dp, top = 44.dp), fontSize = 10.sp, color = cs.onSurfaceVariant)
        Text("враг", Modifier.align(Alignment.BottomEnd).padding(end = 4.dp), fontSize = 10.sp, color = cs.onSurfaceVariant)
    }
}

@Composable
private fun DemoTimeline() {
    val cs = MaterialTheme.colorScheme
    Column {
        Canvas(Modifier.fillMaxWidth().height(40.dp)) {
            val y = size.height / 2
            drawLine(cs.outline, Offset(0f, y), Offset(size.width, y), 4f, cap = StrokeCap.Round)
            listOf(.1f, .32f, .55f, .8f).forEachIndexed { i, x -> drawCircle(listOf(cs.primary, cs.tertiary, cs.error, cs.secondary)[i], if (i == 2) 14f else 10f, Offset(size.width * x, y)) }
        }
        Row { listOf("встреча", "ссора", "поворот", "развязка").forEach { Text(it, Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center, color = cs.onSurfaceVariant) } }
    }
}

@Composable
private fun DemoHeatmap() {
    val cs = MaterialTheme.colorScheme
    val rows = listOf("Дорога" to listOf(.2f, .5f, .9f, .6f), "Дом" to listOf(.9f, .4f, .2f, .8f), "Страх" to listOf(.1f, .7f, .8f, .3f))
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (name, w) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, Modifier.width(64.dp), fontSize = 12.sp)
                w.forEach { v -> Box(Modifier.weight(1f).height(20.dp).clip(RoundedCornerShape(5.dp)).background(cs.primary.copy(alpha = 0.12f + v * 0.85f))) }
            }
        }
        Caption("строки — темы, столбцы — части книги")
    }
}

@Composable
private fun DemoBudget() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row { Text("Облако в этом месяце", Modifier.weight(1f), fontSize = 13.sp); Text("\$1.20 из \$3", fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(cs.surfaceVariant)) {
            Box(Modifier.fillMaxWidth(0.4f).fillMaxSize().clip(CircleShape).background(cs.primary))
        }
        Caption("при 80% — предупреждение, при 100% — пауза до следующего месяца")
    }
}

@Composable
private fun DemoStack() {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(70.dp, 96.dp)) {
            listOf(Color(0xFF5C6BC0), Color(0xFF26A69A), Color(0xFFEF6C00)).forEachIndexed { i, c ->
                Box(Modifier.padding(start = (i * 8).dp, top = ((2 - i) * 6).dp).size(54.dp, 80.dp).clip(RoundedCornerShape(8.dp)).background(c), contentAlignment = Alignment.Center) {
                    Text("${3 - i}", color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }
        Column(Modifier.padding(start = 12.dp)) {
            Text("Серия · 3 книги", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Caption("тап — книги по порядку; перетащи книгу на стопку — она встанет в конец")
        }
    }
    Spacer(Modifier.height(0.dp).background(cs.surface))
}

@Composable
private fun DemoSearch() {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("елка" to "ёлка", "расколников" to "Раскольников").forEach { (q, hit) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(50), color = cs.surfaceVariant) { Text("🔎 $q", Modifier.padding(horizontal = 10.dp, vertical = 3.dp), fontSize = 13.sp) }
                Text("  →  ", color = cs.onSurfaceVariant)
                Text(hit, Modifier.background(cs.primary.copy(alpha = .2f)).padding(horizontal = 4.dp), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DemoUndo() {
    val cs = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(14.dp), color = cs.inverseSurface, contentColor = cs.inverseOnSurface) {
        Row(Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("«Туман над рекой» удалена", Modifier.weight(1f), fontSize = 14.sp)
            Text("Отменить", color = cs.inversePrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        }
    }
}

@Composable
private fun DemoPanels() {
    val cs = MaterialTheme.colorScheme
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(84.dp, 112.dp)) {
            val g = 6f
            drawRect(cs.surfaceVariant)
            val cells = listOf(Offset(g, g) to Size(size.width - 2 * g, size.height * .35f), Offset(g, size.height * .35f + 2 * g) to Size(size.width / 2 - 1.5f * g, size.height * .6f - 3 * g),
                Offset(size.width / 2 + g / 2, size.height * .35f + 2 * g) to Size(size.width / 2 - 1.5f * g, size.height * .6f - 3 * g))
            cells.forEachIndexed { i, (o, s) -> drawRect(if (i == 1) cs.primary else cs.outline.copy(alpha = .5f), o, s, style = if (i == 1) androidx.compose.ui.graphics.drawscope.Fill else Stroke(3f)) }
        }
        Column {
            Text("По кадрам", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            Caption("кадр за кадром, справа налево для манги")
        }
    }
}

@Composable
private fun DemoRing() {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val st = Stroke(9.dp.toPx(), cap = StrokeCap.Round); val i = 5.dp.toPx(); val s = Size(size.width - 2 * i, size.height - 2 * i)
                drawArc(cs.surfaceVariant, 0f, 360f, false, Offset(i, i), s, style = st)
                drawArc(cs.primary, -90f, 360f * 0.7f, false, Offset(i, i), s, style = st)
            }
            Text("14", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
        Column(Modifier.padding(start = 14.dp)) {
            Text("14 из 20 мин", fontWeight = FontWeight.SemiBold)
            Caption("осталось 6 мин · дней подряд: 5")
        }
    }
}

@Composable
private fun DemoWeek() {
    val cs = MaterialTheme.colorScheme
    val v = listOf(.3f, .6f, .2f, .8f, .5f, 1f, .7f)
    Column {
        Canvas(Modifier.fillMaxWidth().height(70.dp)) {
            val gap = 8.dp.toPx(); val w = (size.width - gap * 6) / 7
            v.forEachIndexed { k, x ->
                drawRoundRect(cs.surfaceVariant, Offset(k * (w + gap), 0f), Size(w, size.height), CornerRadius(6.dp.toPx()))
                drawRoundRect(cs.primary, Offset(k * (w + gap), size.height * (1 - x)), Size(w, size.height * x), CornerRadius(6.dp.toPx()))
            }
        }
        Row { listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс").forEach { Text(it, Modifier.weight(1f), fontSize = 11.sp, textAlign = TextAlign.Center, color = cs.onSurfaceVariant) } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DemoLadder() {
    val cs = MaterialTheme.colorScheme
    val steps = listOf(1, 5, 10, 20, 50, 100, 200, 300, 500, 1000)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("📚 Книжная полка — 27 книг", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            steps.forEachIndexed { i, n ->
                val got = 27 >= n
                Surface(shape = RoundedCornerShape(50), color = if (got) cs.tertiaryContainer else cs.surfaceVariant) {
                    Text((if (got) io.github.galis228.materialereader.data.Achievement.MEDALS[i] + " " else "") + "$n", Modifier.padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 12.sp,
                        color = if (got) cs.onTertiaryContainer else cs.onSurfaceVariant)
                }
            }
        }
        Caption("Платина пройдена, дальше — Изумруд на 50 книгах")
    }
}
