package io.github.galis228.materialereader.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class ReaderTheme(val label: String) { PAPER("Бумага"), LIGHT("Светлая"), DARK("Тёмная"), NIGHT("Ночь OLED"), YOU("Material You") }
enum class ReaderFont(val label: String) {
    LITERATA("Literata"), PT_SERIF("PT Serif"), LORA("Lora"), GARAMOND("EB Garamond"),
    PT_SANS("PT Sans"), FIRA("Fira Sans"), ANDIKA("Andika"), GOLOS("Golos Text — легко читается"), DYSLEXIC("OpenDyslexic — при дислексии"),
    SERIF("Системный с засечками"), SANS("Системный"), MONO("Моно"), CUSTOM("Свой шрифт"),
}
enum class ReadMode(val label: String) { SCROLL("Прокрутка"), PAGES("Страницы") }
enum class PageAnim(val label: String) {
    SLIDE("Сдвиг"), COVER("Наложение"), FADE("Затухание"),
    ROLL("Рулон"),
    NONE("Без анимации");

    val isCurl get() = this == ROLL
}

/** Where the app's colors come from. */
enum class ComicView(val label: String) { PAGES("Страницы"), PANELS("По кадрам"), WEBTOON("Лента") }

enum class AppColor(val label: String) { WALLPAPER("Из обоев"), COVER("Из обложки книги"), CLASSIC("Зелёная классика") }
enum class DarkMode(val label: String) { SYSTEM("Как в системе"), LIGHT("Светлая"), DARK("Тёмная") }

/** An ornament under chapter headings. */
enum class ChapterDecor(val label: String, val glyph: String) {
    NONE("Нет", ""), LINE("Линия", ""), FLEURON("Виньетка", "❦"), STARS("Звёздочки", "✦  ✦  ✦"), DOTS("Точки", "·   ·   ·"),
}

enum class Ambient(val label: String) { NONE("Тишина"), RAIN("Дождь"), FIRE("Камин"), SEA("Море"), WIND("Ветер") }

data class ReaderSettings(
    val fontSize: Float = 19f,
    val lineHeight: Float = 1.55f,
    val margin: Float = 24f,
    val font: ReaderFont = ReaderFont.LITERATA,
    val theme: ReaderTheme = ReaderTheme.PAPER,
    val justify: Boolean = true,
    val volumeKeys: Boolean = true,
    val keepScreenOn: Boolean = true,
    val tapToTurn: Boolean = true,
    val mode: ReadMode = ReadMode.PAGES,
    val anim: PageAnim = PageAnim.SLIDE,
    val twoPages: Boolean = true,
    val mangaRtl: Boolean = false,
    /** Comics: whole pages, panel by panel, or one long strip (webtoon). */
    val comicView: ComicView = ComicView.PAGES,
    /** Comics: trim white/black margins around the drawing. */
    val comicCrop: Boolean = false,
    /** Comics: a bit more contrast for faded scans. */
    val comicContrast: Boolean = false,
    /** Comics: open the next volume/chapter of the series at the end. */
    val comicAutoNext: Boolean = true,
    /** -1 = follow the system. */
    val brightness: Float = -1f,
    val warmth: Float = 0f,
    /** 0 = take from the theme. */
    val textColor: Long = 0L,
    val bgColor: Long = 0L,
    val simpleMode: Boolean = false,
    /** Hyphenate long words at line ends. */
    val hyphenate: Boolean = true,
    /** Bold first part of every word. */
    val bionic: Boolean = false,
    /** Switch to the night theme from 21:00 to 7:00. */
    val autoNight: Boolean = false,
    /** A light tick of vibration on each page turn. */
    val turnHaptic: Boolean = true,
    /** A quiet paper sound on each page turn. */
    val turnSound: Boolean = false,
    /** Reading ruler: a band over the lines being read (JSON of [io.github.galis228.materialereader.ui.RulerCfg]); "" = off. */
    val ruler: String = "",
    /** Night theme schedule, hours 0–23: from [nightFrom] to [nightTo]. */
    val nightFrom: Int = 21,
    val nightTo: Int = 7,
    /** A tap anywhere but the left edge turns forward; controls sit at the bottom. */
    val oneHand: Boolean = false,
    /** Translation under each paragraph (scroll mode). */
    val bilingual: Boolean = false,
    /** Auto-scroll speed, lines per minute. */
    val autoScrollLpm: Float = 18f,
    val ambient: Ambient = Ambient.NONE,
    val ambientVolume: Float = 0.5f,
    /** Bedtime timer length in minutes. */
    val bedtimeMinutes: Int = 20,
    /** Large first letter of a chapter. */
    val dropCap: Boolean = false,
    /** Hide what lies ahead: later chapters in the contents and the total page count. */
    val noSpoilers: Boolean = false,
    /** What a tap does in each of the 9 screen zones (3×3, row by row). */
    val tapZones: List<TapAction> = TapAction.DEFAULT_ZONES,
    val doubleTap: TapAction = TapAction.NONE,
    val twoFingerUp: TapAction = TapAction.NONE,
    val twoFingerDown: TapAction = TapAction.NONE,
    /** Color of footnote marks; 0 = a color picked to stand out from the theme. */
    val noteColor: Long = 0L,
    val appColor: AppColor = AppColor.WALLPAPER,
    val darkMode: DarkMode = DarkMode.SYSTEM,
    /** Pure black surfaces in the dark theme (OLED). */
    val amoled: Boolean = false,
    /** How deep AI explanations go: 0 = like for a child … 3 = academic. */
    val aiLevel: Int = 1,
    /** Library screen layout. */
    val libraryLayout: LibraryLayout = LibraryLayout.TABS,
    /** Extra space between letters, in em (0 = as the font is drawn). */
    val letterSpacing: Float = 0f,
    /** Paragraph focus: the paragraph being read stays bright, the rest of the page fades. */
    val focusPara: Boolean = false,
    /** On opening a book, mark for a few seconds the line where reading stopped. */
    val resumeMark: Boolean = true,
    /** Slide a finger up or down the left edge for brightness, the right edge for the warm filter. */
    val edgeSwipe: Boolean = true,
    val chapterDecor: ChapterDecor = ChapterDecor.NONE,
    /** Hanging punctuation: quotes and dashes at the start of a line stand in the margin. */
    val hangPunct: Boolean = false,
    /** The night theme comes on by itself in a dark room (light sensor). */
    val nightByLight: Boolean = false,
)

enum class LibraryLayout(val label: String) { TABS("Вкладки-полки"), ROWS("Полки рядами") }

/** Actions for screen zones and gestures. */
enum class TapAction(val label: String) {
    NONE("Ничего"), NEXT("Дальше"), PREV("Назад"), MENU("Меню"), BOOKMARK("Закладка"), AI("ИИ"),
    SEARCH("Поиск"), CONTENTS("Оглавление"), NIGHT("День / ночь"), BACK_IN_HISTORY("Назад по переходам");

    companion object {
        val DEFAULT_ZONES = listOf(PREV, MENU, NEXT, PREV, MENU, NEXT, PREV, MENU, NEXT)
        fun parse(s: String?): List<TapAction>? = s?.split(',')?.mapNotNull { runCatching { valueOf(it) }.getOrNull() }?.takeIf { it.size == 9 }
    }
}

private val Context.store by preferencesDataStore("reader_settings")

class SettingsRepo(private val ctx: Context) {
    private object K {
        val size = floatPreferencesKey("size")
        val line = floatPreferencesKey("line")
        val margin = floatPreferencesKey("margin")
        val font = stringPreferencesKey("font")
        val theme = stringPreferencesKey("theme")
        val justify = booleanPreferencesKey("justify")
        val volume = booleanPreferencesKey("volume")
        val screenOn = booleanPreferencesKey("screen_on")
        val tap = booleanPreferencesKey("tap")
        val mode = stringPreferencesKey("mode")
        val anim = stringPreferencesKey("anim")
        val two = booleanPreferencesKey("two_pages")
        val rtl = booleanPreferencesKey("manga_rtl")
        val comicView = stringPreferencesKey("comic_view")
        val comicCrop = booleanPreferencesKey("comic_crop")
        val comicContrast = booleanPreferencesKey("comic_contrast")
        val comicNext = booleanPreferencesKey("comic_next")
        val bright = floatPreferencesKey("brightness")
        val warm = floatPreferencesKey("warmth")
        val textColor = androidx.datastore.preferences.core.longPreferencesKey("text_color")
        val bgColor = androidx.datastore.preferences.core.longPreferencesKey("bg_color")
        val simple = booleanPreferencesKey("simple_mode")
        val hyph = booleanPreferencesKey("hyphenate")
        val bionic = booleanPreferencesKey("bionic")
        val autoNight = booleanPreferencesKey("auto_night")
        val turnHaptic = booleanPreferencesKey("turn_haptic")
        val turnSound = booleanPreferencesKey("turn_sound")
        val ruler = androidx.datastore.preferences.core.stringPreferencesKey("ruler")
        val nightFrom = androidx.datastore.preferences.core.intPreferencesKey("night_from")
        val nightTo = androidx.datastore.preferences.core.intPreferencesKey("night_to")
        val oneHand = booleanPreferencesKey("one_hand")
        val bilingual = booleanPreferencesKey("bilingual")
        val lpm = floatPreferencesKey("autoscroll_lpm")
        val ambient = stringPreferencesKey("ambient")
        val ambientVol = floatPreferencesKey("ambient_volume")
        val bedtime = androidx.datastore.preferences.core.intPreferencesKey("bedtime_min")
        val dropCap = booleanPreferencesKey("drop_cap")
        val noSpoilers = booleanPreferencesKey("no_spoilers")
        val zones = stringPreferencesKey("tap_zones")
        val dbl = stringPreferencesKey("double_tap")
        val twoUp = stringPreferencesKey("two_up")
        val twoDown = stringPreferencesKey("two_down")
        val noteColor = androidx.datastore.preferences.core.longPreferencesKey("note_color")
        val appColor = stringPreferencesKey("app_color")
        val darkMode = stringPreferencesKey("dark_mode")
        val amoled = booleanPreferencesKey("amoled")
        val aiLevel = androidx.datastore.preferences.core.intPreferencesKey("ai_level")
        val libLayout = stringPreferencesKey("library_layout")
        val letterSp = floatPreferencesKey("letter_spacing")
        val focusPara = booleanPreferencesKey("focus_para")
        val resumeMark = booleanPreferencesKey("resume_mark")
        val edgeSwipe = booleanPreferencesKey("edge_swipe")
        val decor = stringPreferencesKey("chapter_decor")
        val hang = booleanPreferencesKey("hang_punct")
        val nightLight = booleanPreferencesKey("night_by_light")
    }

    val settings: Flow<ReaderSettings> = ctx.store.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings(): ReaderSettings {
        val d = ReaderSettings()
        return ReaderSettings(
            fontSize = this[K.size] ?: d.fontSize,
            lineHeight = this[K.line] ?: d.lineHeight,
            margin = this[K.margin] ?: d.margin,
            font = this[K.font]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() } ?: d.font,
            theme = this[K.theme]?.let { runCatching { ReaderTheme.valueOf(it) }.getOrNull() } ?: d.theme,
            justify = this[K.justify] ?: d.justify,
            volumeKeys = this[K.volume] ?: d.volumeKeys,
            keepScreenOn = this[K.screenOn] ?: d.keepScreenOn,
            tapToTurn = this[K.tap] ?: d.tapToTurn,
            mode = this[K.mode]?.let { runCatching { ReadMode.valueOf(it) }.getOrNull() } ?: d.mode,
            anim = this[K.anim]?.let { if (it == "CURL" || it == "BEND" || it == "FLIP") PageAnim.ROLL else runCatching { PageAnim.valueOf(it) }.getOrNull() } ?: d.anim,
            twoPages = this[K.two] ?: d.twoPages,
            mangaRtl = this[K.rtl] ?: d.mangaRtl,
            comicView = this[K.comicView]?.let { v -> runCatching { ComicView.valueOf(v) }.getOrNull() } ?: d.comicView,
            comicCrop = this[K.comicCrop] ?: d.comicCrop,
            comicContrast = this[K.comicContrast] ?: d.comicContrast,
            comicAutoNext = this[K.comicNext] ?: d.comicAutoNext,
            brightness = this[K.bright] ?: d.brightness,
            warmth = this[K.warm] ?: d.warmth,
            textColor = this[K.textColor] ?: d.textColor,
            bgColor = this[K.bgColor] ?: d.bgColor,
            simpleMode = this[K.simple] ?: d.simpleMode,
            hyphenate = this[K.hyph] ?: d.hyphenate,
            bionic = this[K.bionic] ?: d.bionic,
            autoNight = this[K.autoNight] ?: d.autoNight,
            turnHaptic = this[K.turnHaptic] ?: d.turnHaptic, turnSound = this[K.turnSound] ?: d.turnSound, ruler = this[K.ruler] ?: d.ruler,
            nightFrom = this[K.nightFrom] ?: d.nightFrom, nightTo = this[K.nightTo] ?: d.nightTo,
            oneHand = this[K.oneHand] ?: d.oneHand,
            bilingual = this[K.bilingual] ?: d.bilingual,
            autoScrollLpm = this[K.lpm] ?: d.autoScrollLpm,
            ambient = this[K.ambient]?.let { runCatching { Ambient.valueOf(it) }.getOrNull() } ?: d.ambient,
            ambientVolume = this[K.ambientVol] ?: d.ambientVolume,
            bedtimeMinutes = this[K.bedtime] ?: d.bedtimeMinutes,
            dropCap = this[K.dropCap] ?: d.dropCap,
            noSpoilers = this[K.noSpoilers] ?: d.noSpoilers,
            tapZones = TapAction.parse(this[K.zones]) ?: d.tapZones,
            doubleTap = this[K.dbl]?.let { runCatching { TapAction.valueOf(it) }.getOrNull() } ?: d.doubleTap,
            twoFingerUp = this[K.twoUp]?.let { runCatching { TapAction.valueOf(it) }.getOrNull() } ?: d.twoFingerUp,
            twoFingerDown = this[K.twoDown]?.let { runCatching { TapAction.valueOf(it) }.getOrNull() } ?: d.twoFingerDown,
            noteColor = this[K.noteColor] ?: d.noteColor,
            appColor = this[K.appColor]?.let { runCatching { AppColor.valueOf(it) }.getOrNull() } ?: d.appColor,
            darkMode = this[K.darkMode]?.let { runCatching { DarkMode.valueOf(it) }.getOrNull() } ?: d.darkMode,
            amoled = this[K.amoled] ?: d.amoled,
            aiLevel = this[K.aiLevel] ?: d.aiLevel,
            libraryLayout = this[K.libLayout]?.let { runCatching { LibraryLayout.valueOf(it) }.getOrNull() } ?: d.libraryLayout,
            letterSpacing = this[K.letterSp] ?: d.letterSpacing, focusPara = this[K.focusPara] ?: d.focusPara,
            resumeMark = this[K.resumeMark] ?: d.resumeMark, edgeSwipe = this[K.edgeSwipe] ?: d.edgeSwipe,
            chapterDecor = this[K.decor]?.let { runCatching { ChapterDecor.valueOf(it) }.getOrNull() } ?: d.chapterDecor,
            hangPunct = this[K.hang] ?: d.hangPunct, nightByLight = this[K.nightLight] ?: d.nightByLight,
        )
    }

    /**
     * Saves [s]. With [base] (the settings [s] was derived from) only the fields that actually
     * changed are written, so a stale copy can never undo a change made elsewhere in the meantime
     * (e.g. a theme picked a moment before the font).
     */
    suspend fun update(s: ReaderSettings, base: ReaderSettings? = null) {
        if (base == null) { ctx.store.edit { it.write(s) }; return }
        val before = androidx.datastore.preferences.core.mutablePreferencesOf().apply { write(base) }.asMap()
        val after = androidx.datastore.preferences.core.mutablePreferencesOf().apply { write(s) }.asMap()
        val changed = after.filter { (k, v) -> before[k] != v }
        val removed = before.keys - after.keys
        if (changed.isEmpty() && removed.isEmpty()) return
        ctx.store.edit { p ->
            @Suppress("UNCHECKED_CAST")
            changed.forEach { (k, v) -> p[k as Preferences.Key<Any>] = v }
            removed.forEach { p.remove(it) }
        }
    }

    private fun androidx.datastore.preferences.core.MutablePreferences.write(s: ReaderSettings) {
        val it = this
            it[K.size] = s.fontSize; it[K.line] = s.lineHeight; it[K.margin] = s.margin
            it[K.font] = s.font.name; it[K.theme] = s.theme.name; it[K.justify] = s.justify
            it[K.volume] = s.volumeKeys; it[K.screenOn] = s.keepScreenOn; it[K.tap] = s.tapToTurn
            it[K.mode] = s.mode.name; it[K.anim] = s.anim.name; it[K.two] = s.twoPages; it[K.rtl] = s.mangaRtl
            it[K.comicView] = s.comicView.name; it[K.comicCrop] = s.comicCrop; it[K.comicContrast] = s.comicContrast; it[K.comicNext] = s.comicAutoNext
            it[K.bright] = s.brightness; it[K.warm] = s.warmth
            it[K.textColor] = s.textColor; it[K.bgColor] = s.bgColor; it[K.simple] = s.simpleMode
            it[K.hyph] = s.hyphenate; it[K.bionic] = s.bionic; it[K.autoNight] = s.autoNight; it[K.turnHaptic] = s.turnHaptic; it[K.turnSound] = s.turnSound; it[K.ruler] = s.ruler; it[K.nightFrom] = s.nightFrom; it[K.nightTo] = s.nightTo; it[K.oneHand] = s.oneHand
            it[K.bilingual] = s.bilingual; it[K.lpm] = s.autoScrollLpm; it[K.ambient] = s.ambient.name
            it[K.ambientVol] = s.ambientVolume; it[K.bedtime] = s.bedtimeMinutes
            it[K.dropCap] = s.dropCap; it[K.noSpoilers] = s.noSpoilers; it[K.zones] = s.tapZones.joinToString(",") { a -> a.name }
            it[K.dbl] = s.doubleTap.name; it[K.twoUp] = s.twoFingerUp.name; it[K.twoDown] = s.twoFingerDown.name
            it[K.noteColor] = s.noteColor
            it[K.appColor] = s.appColor.name; it[K.darkMode] = s.darkMode.name; it[K.amoled] = s.amoled
            it[K.aiLevel] = s.aiLevel; it[K.libLayout] = s.libraryLayout.name
            it[K.letterSp] = s.letterSpacing; it[K.focusPara] = s.focusPara; it[K.resumeMark] = s.resumeMark; it[K.edgeSwipe] = s.edgeSwipe
            it[K.decor] = s.chapterDecor.name; it[K.hang] = s.hangPunct; it[K.nightLight] = s.nightByLight
    }
}

/** Reader settings one book keeps for itself (font, size, spacing, colors, mode); the rest stays common. */
object BookPrefs {
    fun of(s: ReaderSettings): String = org.json.JSONObject()
        .put("size", s.fontSize.toDouble()).put("line", s.lineHeight.toDouble()).put("margin", s.margin.toDouble())
        .put("font", s.font.name).put("theme", s.theme.name).put("justify", s.justify).put("text", s.textColor).put("bg", s.bgColor)
        .put("mode", s.mode.name).put("hyph", s.hyphenate).toString()

    fun apply(s: ReaderSettings, json: String): ReaderSettings {
        if (json.isBlank()) return s
        val o = runCatching { org.json.JSONObject(json) }.getOrNull() ?: return s
        return s.copy(
            fontSize = o.optDouble("size", s.fontSize.toDouble()).toFloat(), lineHeight = o.optDouble("line", s.lineHeight.toDouble()).toFloat(),
            margin = o.optDouble("margin", s.margin.toDouble()).toFloat(),
            font = runCatching { ReaderFont.valueOf(o.getString("font")) }.getOrDefault(s.font),
            theme = runCatching { ReaderTheme.valueOf(o.getString("theme")) }.getOrDefault(s.theme),
            justify = o.optBoolean("justify", s.justify), textColor = o.optLong("text", s.textColor), bgColor = o.optLong("bg", s.bgColor),
            mode = runCatching { ReadMode.valueOf(o.getString("mode")) }.getOrDefault(s.mode), hyphenate = o.optBoolean("hyph", s.hyphenate),
        )
    }

    /** [new] with the book's own keys put back to the common values: what goes to the common settings. */
    fun keepCommon(new: ReaderSettings, common: ReaderSettings) = new.copy(
        fontSize = common.fontSize, lineHeight = common.lineHeight, margin = common.margin, font = common.font, theme = common.theme,
        justify = common.justify, textColor = common.textColor, bgColor = common.bgColor, mode = common.mode, hyphenate = common.hyphenate,
    )
}
