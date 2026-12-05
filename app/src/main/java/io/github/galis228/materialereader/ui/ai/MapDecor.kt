package io.github.galis228.materialereader.ui.ai

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The decoration of «Карта мест»: what kind of place a pin is (a church, a castle, a port…), the landscape each style
 * fills the empty ground with, water with a shore, waves and boats, and the dress of an old map — a frame, a wind rose,
 * a cartouche with the title, a scale bar and stains on the paper.
 */

enum class PlaceKind { CHURCH, CASTLE, PALACE, HOUSE, TAVERN, PORT, FOREST, MOUNTAIN, BRIDGE, SQUARE, PRISON, SHIP, STATION, TOWER, GARDEN, CITY, VILLAGE, WATER, SHOP, SCHOOL, NONE }

object MapDecor {
    private val KINDS: List<Pair<PlaceKind, List<String>>> = listOf(
        PlaceKind.CHURCH to listOf("собор", "церк", "храм", "часовн", "монастыр", "аббат", "капелл", "базилик", "мечет", "синагог", "пагод", "святилищ", "church", "cathedral", "temple", "abbey", "chapel"),
        PlaceKind.CASTLE to listOf("замок", "замк", "крепост", "цитадел", "форт", "бастион", "кремл", "castle", "fortress", "citadel", "keep"),
        PlaceKind.PALACE to listOf("палаццо", "дворец", "дворц", "вилл", "особняк", "усадьб", "поместь", "резиденц", "palace", "palazzo", "villa", "manor", "mansion"),
        PlaceKind.TAVERN to listOf("таверн", "трактир", "кабак", "бар ", "паб", "харчевн", "постоял", "гостиниц", "отель", "кафе", "ресторан", "бордел", "tavern", "inn", "pub", "hotel", "cafe"),
        PlaceKind.PORT to listOf("порт", "гавань", "пристан", "причал", "верф", "доки", "набережн", "harbor", "harbour", "port", "dock", "pier"),
        PlaceKind.SHIP to listOf("корабл", "судн", "галер", "фрегат", "шхун", "лодк", "ship", "boat", "galleon"),
        PlaceKind.FOREST to listOf("лес", "роща", "чащ", "бор ", "тайг", "джунгл", "forest", "wood", "grove"),
        PlaceKind.MOUNTAIN to listOf("гора", "горы", "горе", "горн", "хреб", "перевал", "скал", "утёс", "утес", "вершин", "пещер", "mountain", "peak", "cliff", "cave", "pass"),
        PlaceKind.BRIDGE to listOf("мост", "bridge", "ponte"),
        PlaceKind.SQUARE to listOf("площад", "пьяцц", "форум", "рынок", "базар", "ярмарк", "square", "piazza", "plaza", "market"),
        PlaceKind.PRISON to listOf("тюрьм", "темниц", "каземат", "застенок", "лагер", "острог", "prison", "jail", "dungeon"),
        PlaceKind.STATION to listOf("вокзал", "станц", "аэропорт", "космодром", "депо", "station", "airport", "spaceport"),
        PlaceKind.TOWER to listOf("башн", "колокольн", "маяк", "кампанил", "tower", "lighthouse", "campanile"),
        PlaceKind.GARDEN to listOf("сад", "парк", "оранжере", "кладбищ", "garden", "park", "cemetery"),
        PlaceKind.SCHOOL to listOf("школ", "академ", "университет", "библиотек", "лицей", "гимнази", "school", "academy", "university", "library"),
        PlaceKind.SHOP to listOf("лавк", "магазин", "мастерск", "кузниц", "банк", "контор", "shop", "store", "workshop", "bank", "forge"),
        PlaceKind.WATER to listOf("река", "реки", "реке", "озер", "море", "морск", "залив", "канал", "пруд", "лагун", "океан", "river", "lake", "sea", "bay", "canal", "ocean"),
        PlaceKind.VILLAGE to listOf("деревн", "село", "селе", "селени", "посёлок", "поселок", "хутор", "аул", "village", "hamlet"),
        PlaceKind.CITY to listOf("город", "столиц", "империя", "королевств", "княжеств", "республик", "city", "town", "capital", "kingdom"),
        PlaceKind.HOUSE to listOf("дом", "квартир", "комнат", "хижин", "изб", "лачуг", "house", "home", "flat", "hut", "cottage"),
    )

    /** What kind of place it is, from its name first and then its description. */
    fun kindOf(name: String, about: String): PlaceKind {
        fun find(s: String): PlaceKind? { val l = " " + s.lowercase() + " "; return KINDS.firstOrNull { (_, ws) -> ws.any { w -> l.contains(" $w") || l.contains("-$w") } }?.first }
        return find(name) ?: find(about.take(80)) ?: PlaceKind.NONE
    }

    /** A small white picture of the place kind inside a pin of radius [r]. */
    fun DrawScope.placeIcon(k: PlaceKind, c: Offset, r: Float, ink: Color) {
        val u = r / 10f
        fun p(vararg xy: Float) = Path().apply { moveTo(c.x + xy[0] * u, c.y + xy[1] * u); var i = 2; while (i < xy.size) { lineTo(c.x + xy[i] * u, c.y + xy[i + 1] * u); i += 2 }; close() }
        fun rect(x: Float, y: Float, w: Float, h: Float) = drawRect(ink, Offset(c.x + x * u, c.y + y * u), Size(w * u, h * u))
        when (k) {
            PlaceKind.CHURCH -> { rect(-4f, -1f, 8f, 7f); drawPath(p(-5f, -1f, 0f, -6f, 5f, -1f), ink); rect(-.6f, -10f, 1.2f, 4f); rect(-2f, -8.8f, 4f, 1.2f) }
            PlaceKind.CASTLE -> { rect(-6f, -2f, 12f, 8f); for (x in listOf(-6f, -2f, 2f)) rect(x, -5f, 2.5f, 3f); rect(4f, -5f, 2f, 3f); drawRect(Color.Black.copy(alpha = .35f), Offset(c.x - 1.5f * u, c.y + 2f * u), Size(3f * u, 4f * u)) }
            PlaceKind.PALACE -> { rect(-7f, -1f, 14f, 7f); drawPath(p(-7.5f, -1f, 0f, -5f, 7.5f, -1f), ink); for (x in listOf(-5f, -2f, 1f, 4f)) drawRect(Color.Black.copy(alpha = .3f), Offset(c.x + x * u, c.y + 1f * u), Size(1.2f * u, 4f * u)) }
            PlaceKind.HOUSE, PlaceKind.VILLAGE -> { rect(-4.5f, -1f, 9f, 7f); drawPath(p(-6f, -1f, 0f, -6.5f, 6f, -1f), ink) }
            PlaceKind.TAVERN -> { drawPath(Path().apply { moveTo(c.x - 4 * u, c.y - 5 * u); lineTo(c.x + 3 * u, c.y - 5 * u); lineTo(c.x + 2.5f * u, c.y + 5 * u); lineTo(c.x - 3.5f * u, c.y + 5 * u); close() }, ink)
                drawArc(ink, -90f, 180f, false, Offset(c.x + 1.5f * u, c.y - 3 * u), Size(5 * u, 5 * u), style = Stroke(1.4f * u)) }
            PlaceKind.PORT -> { drawCircle(ink, 1.6f * u, Offset(c.x, c.y - 5 * u), style = Stroke(1.2f * u)); drawLine(ink, Offset(c.x, c.y - 3.4f * u), Offset(c.x, c.y + 5 * u), 1.4f * u)
                drawLine(ink, Offset(c.x - 3 * u, c.y - 1.5f * u), Offset(c.x + 3 * u, c.y - 1.5f * u), 1.4f * u)
                drawArc(ink, 20f, 140f, false, Offset(c.x - 5 * u, c.y - 1f * u), Size(10 * u, 7 * u), style = Stroke(1.4f * u)) }
            PlaceKind.SHIP -> { drawPath(p(-6f, 2f, 6f, 2f, 4f, 5f, -4f, 5f), ink); drawLine(ink, Offset(c.x, c.y + 2 * u), Offset(c.x, c.y - 7 * u), 1.2f * u); drawPath(p(.5f, -6f, 5f, 0f, .5f, 0f), ink) }
            PlaceKind.FOREST, PlaceKind.GARDEN -> { drawPath(p(-6f, 4f, -3f, -4f, 0f, 4f), ink); drawPath(p(-1f, 5f, 2.5f, -6f, 6f, 5f), ink) }
            PlaceKind.MOUNTAIN -> { drawPath(p(-7f, 5f, -2f, -4f, 1f, 1f, 3f, -2f, 7f, 5f), ink); drawPath(p(-3.3f, -1.6f, -2f, -4f, -.7f, -1.6f), Color.Black.copy(alpha = .25f)) }
            PlaceKind.BRIDGE -> { drawArc(ink, 180f, 180f, false, Offset(c.x - 6 * u, c.y - 2 * u), Size(12 * u, 9 * u), style = Stroke(1.6f * u)); drawLine(ink, Offset(c.x - 7 * u, c.y + .5f * u), Offset(c.x + 7 * u, c.y + .5f * u), 1.6f * u) }
            PlaceKind.SQUARE -> { drawCircle(ink, 5f * u, c, style = Stroke(1.4f * u)); drawCircle(ink, 1.8f * u, c) }
            PlaceKind.PRISON -> { rect(-5f, -5f, 10f, 10f); for (x in listOf(-3f, -.6f, 1.8f)) drawRect(Color.Black.copy(alpha = .45f), Offset(c.x + x * u, c.y - 4f * u), Size(1f * u, 8f * u)) }
            PlaceKind.STATION -> { drawRoundRect(ink, Offset(c.x - 4.5f * u, c.y - 5 * u), Size(9 * u, 8 * u), CornerRadius(2 * u)); drawLine(ink, Offset(c.x - 3 * u, c.y + 3 * u), Offset(c.x - 5 * u, c.y + 6 * u), 1.2f * u); drawLine(ink, Offset(c.x + 3 * u, c.y + 3 * u), Offset(c.x + 5 * u, c.y + 6 * u), 1.2f * u) }
            PlaceKind.TOWER -> { rect(-2.5f, -3f, 5f, 9f); drawPath(p(-3.5f, -3f, 0f, -8f, 3.5f, -3f), ink) }
            PlaceKind.CITY -> { rect(-6f, -1f, 4f, 6f); rect(-2f, -5f, 4f, 10f); rect(2f, -2f, 4f, 7f) }
            PlaceKind.WATER -> repeat(3) { k -> drawArc(ink, 200f, 140f, false, Offset(c.x - 6 * u, c.y - 5 * u + k * 3.5f * u), Size(6 * u, 3 * u), style = Stroke(1.3f * u)); drawArc(ink, 200f, 140f, false, Offset(c.x, c.y - 5 * u + k * 3.5f * u), Size(6 * u, 3 * u), style = Stroke(1.3f * u)) }
            PlaceKind.SCHOOL -> { drawPath(p(-6f, -1f, 0f, -4f, 6f, -1f, 0f, 2f), ink); rect(-3.5f, 0f, 7f, 4f) }
            PlaceKind.SHOP -> { rect(-5f, -1f, 10f, 6f); for (k in 0..3) drawRect(if (k % 2 == 0) ink else Color.Black.copy(alpha = .3f), Offset(c.x + (-5f + k * 2.5f) * u, c.y - 4f * u), Size(2.5f * u, 3f * u)) }
            PlaceKind.NONE -> {}
        }
    }

    // ---------------- the landscape ----------------

    private fun h(s: String, k: Int) = ((s.hashCode() * 31 + k * 977).toLong() and 0xFFFF).toFloat() / 0xFFFF

    private fun DrawScope.tree(o: Offset, s: Float, crown: Color, trunk: Color) {
        drawRect(trunk, Offset(o.x - s * .12f, o.y - s * .1f), Size(s * .24f, s * .5f))
        drawCircle(crown, s * .45f, Offset(o.x, o.y - s * .45f)); drawCircle(crown.copy(alpha = .8f), s * .3f, Offset(o.x - s * .3f, o.y - s * .2f))
    }
    private fun DrawScope.fir(o: Offset, s: Float, c: Color) = drawPath(Path().apply { moveTo(o.x - s * .45f, o.y + s * .3f); lineTo(o.x, o.y - s * .8f); lineTo(o.x + s * .45f, o.y + s * .3f); close() }, c)
    private fun DrawScope.house(o: Offset, s: Float, wall: Color, roof: Color) {
        drawRect(wall, Offset(o.x - s * .4f, o.y - s * .35f), Size(s * .8f, s * .6f))
        drawPath(Path().apply { moveTo(o.x - s * .52f, o.y - s * .33f); lineTo(o.x, o.y - s * .8f); lineTo(o.x + s * .52f, o.y - s * .33f); close() }, roof)
    }
    private fun DrawScope.mountain(o: Offset, s: Float, c: Color, snow: Color?) {
        drawPath(Path().apply { moveTo(o.x - s, o.y + s * .35f); lineTo(o.x, o.y - s * .8f); lineTo(o.x + s, o.y + s * .35f); close() }, c)
        snow?.let { drawPath(Path().apply { moveTo(o.x - s * .28f, o.y - s * .48f); lineTo(o.x, o.y - s * .8f); lineTo(o.x + s * .28f, o.y - s * .48f); lineTo(o.x, o.y - s * .38f); close() }, it) }
    }
    private fun DrawScope.waves(o: Offset, s: Float, c: Color) = repeat(2) { k -> drawArc(c, 200f, 140f, false, Offset(o.x - s + k * s, o.y - s * .3f), Size(s, s * .5f), style = Stroke(s * .12f)) }
    private fun DrawScope.boat(o: Offset, s: Float, c: Color, sail: Color) {
        drawPath(Path().apply { moveTo(o.x - s * .6f, o.y); lineTo(o.x + s * .6f, o.y); lineTo(o.x + s * .4f, o.y + s * .25f); lineTo(o.x - s * .4f, o.y + s * .25f); close() }, c)
        drawPath(Path().apply { moveTo(o.x, o.y - s * .7f); lineTo(o.x + s * .45f, o.y - s * .05f); lineTo(o.x, o.y - s * .05f); close() }, sail)
    }
    private fun DrawScope.field(o: Offset, s: Float, c: Color) = rotate(18f, o) {
        drawRect(c.copy(alpha = .35f), Offset(o.x - s * .6f, o.y - s * .35f), Size(s * 1.2f, s * .7f))
        repeat(4) { k -> drawLine(c.copy(alpha = .6f), Offset(o.x - s * .6f, o.y - s * .3f + k * s * .2f), Offset(o.x + s * .6f, o.y - s * .3f + k * s * .2f), s * .04f) }
    }

    /**
     * Fills the free ground between the pins with the style's landscape. [avoid] are the pins (with their labels below),
     * [bandY] a strip to keep clear (the river), [kinds] tell what the book has (a port brings boats, mountains bring peaks).
     */
    fun DrawScope.scenery(style: String, w: Float, worldH: Float, d: Float, avoid: List<Offset>, bandY: Float?, ink: Color, accent: Color, kinds: Set<PlaceKind>) {
        val step = 44f * d
        var y = 26f * d; var row = 0
        while (y < worldH - 10f * d) {
            var x = (if (row % 2 == 0) 18f else 40f) * d
            while (x < w - 12f * d) {
                val o = Offset(x + (h("x$row", x.toInt()) - .5f) * 18f * d, y + (h("y$row", x.toInt()) - .5f) * 14f * d)
                val near = avoid.any { a -> kotlin.math.abs(o.x - a.x) < 38f * d && o.y > a.y - 44f * d && o.y < a.y + 34f * d }
                val inBand = bandY != null && kotlin.math.abs(o.y - bandY) < 40f * d
                val pick = h("p$row", x.toInt())
                if (!near && !inBand && pick < .62f) element(style, o, d, pick, ink, accent, kinds)
                x += step
            }
            y += step * .9f; row++
        }
    }

    private fun DrawScope.element(style: String, o: Offset, d: Float, r: Float, ink: Color, accent: Color, kinds: Set<PlaceKind>) {
        val s = (13f + 7f * r) * d
        val green = Color(0xFF6E8B4E); val dark = Color(0xFF4E6B2E); val trunk = Color(0xFF7A5A3A)
        val roof = Color(0xFFB0563A); val wall = Color(0xFFE9DCC2)
        when (style) {
            "renaissance", "medieval" -> when {
                r < .14f -> { house(o, s, wall, roof); house(o + Offset(s * .7f, s * .15f), s * .8f, wall, roof.copy(alpha = .85f)) }
                r < .2f -> { drawRect(wall, Offset(o.x - s * .18f, o.y - s * .5f), Size(s * .36f, s * .8f)); drawPath(Path().apply { moveTo(o.x - s * .25f, o.y - s * .5f); lineTo(o.x, o.y - s * 1.2f); lineTo(o.x + s * .25f, o.y - s * .5f); close() }, roof) }
                r < .34f -> field(o, s, if (r < .27f) Color(0xFFC9A646) else green)
                r < .44f && kinds.contains(PlaceKind.MOUNTAIN) -> mountain(o, s, Color(0xFFA08F72), Color.White.copy(alpha = .8f))
                else -> tree(o, s * .8f, green.copy(alpha = .75f), trunk)
            }
            "ancient" -> when {
                r < .14f -> { repeat(3) { k -> drawRect(Color(0xFFEDE3CC), Offset(o.x - s * .5f + k * s * .4f, o.y - s * .6f), Size(s * .16f, s * .7f)) }; drawRect(Color(0xFFD9CBA9), Offset(o.x - s * .6f, o.y - s * .75f), Size(s * 1.15f, s * .16f)) }
                r < .3f -> mountain(o, s * .9f, Color(0xFFC9AE84), null)
                else -> { drawCircle(Color(0xFF8C9A5B).copy(alpha = .8f), s * .3f, o); drawCircle(Color(0xFF8C9A5B).copy(alpha = .6f), s * .22f, o + Offset(s * .3f, s * .1f)) }
            }
            "victorian" -> when {
                r < .3f -> { drawRect(Color(0xFF9C8E7E), Offset(o.x - s * .5f, o.y - s * .4f), Size(s, s * .6f)); drawRect(Color(0xFF6E6257), Offset(o.x + s * .2f, o.y - s * .8f), Size(s * .14f, s * .4f))
                    repeat(3) { k -> drawCircle(Color.Gray.copy(alpha = .25f - k * .06f), s * (.14f + k * .06f), Offset(o.x + s * (.3f + k * .15f), o.y - s * (.95f + k * .22f))) } }
                else -> tree(o, s * .7f, Color(0xFF7D8B63).copy(alpha = .7f), trunk)
            }
            "modern" -> when {
                r < .3f -> drawRoundRect(Color(0xFFB9DDB0).copy(alpha = .8f), Offset(o.x - s * .6f, o.y - s * .4f), Size(s * 1.2f, s * .8f), CornerRadius(s * .3f))
                r < .46f -> drawRect(Color(0xFFC9D1D9), Offset(o.x - s * .45f, o.y - s * .45f), Size(s * .9f, s * .9f))
                else -> drawCircle(Color(0xFF8BC48A).copy(alpha = .7f), s * .25f, o)
            }
            "east" -> when {
                r < .14f -> { repeat(3) { k -> val ww = s * (1f - k * .25f); drawPath(Path().apply { moveTo(o.x - ww * .6f, o.y - k * s * .35f); lineTo(o.x + ww * .6f, o.y - k * s * .35f); lineTo(o.x + ww * .4f, o.y - k * s * .35f - s * .2f); lineTo(o.x - ww * .4f, o.y - k * s * .35f - s * .2f); close() }, Color(0xFFB3261E).copy(alpha = .85f)) } }
                r < .3f -> mountain(o, s * 1.1f, ink.copy(alpha = .22f), null)
                else -> { drawRect(Color(0xFF5D4037), Offset(o.x - s * .05f, o.y - s * .2f), Size(s * .1f, s * .5f)); repeat(4) { k -> drawCircle(Color(0xFFF4A7B9).copy(alpha = .8f), s * .2f, o + Offset(cos(k * 1.6f) * s * .25f, -s * .35f + sin(k * 1.6f) * s * .18f)) } }
            }
            "fantasy" -> when {
                r < .25f -> { fir(o, s, dark.copy(alpha = .8f)); fir(o + Offset(s * .45f, s * .15f), s * .8f, dark.copy(alpha = .65f)) }
                r < .4f -> mountain(o, s * 1.1f, Color(0xFF9A8B6A), Color.White.copy(alpha = .7f))
                else -> fir(o, s * .8f, green.copy(alpha = .7f))
            }
            "space" -> when {
                r < .12f -> { drawCircle(accent.copy(alpha = .7f), s * .45f, o); drawOval(accent.copy(alpha = .5f), Offset(o.x - s * .8f, o.y - s * .14f), Size(s * 1.6f, s * .28f), style = Stroke(1.5f * d)) }
                r < .2f -> drawCircle(Color(0xFF8E7CC3).copy(alpha = .55f), s * .3f, o)
                else -> drawCircle(Color.White.copy(alpha = .55f), (1f + 1.5f * r) * d, o)
            }
            "postapoc" -> when {
                r < .2f -> { drawPath(Path().apply { moveTo(o.x - s * .5f, o.y + s * .3f); lineTo(o.x - s * .5f, o.y - s * .4f); lineTo(o.x - s * .2f, o.y - s * .1f); lineTo(o.x + s * .1f, o.y - s * .6f); lineTo(o.x + s * .5f, o.y - s * .2f); lineTo(o.x + s * .5f, o.y + s * .3f); close() }, Color(0xFF8A7F6C)) }
                r < .3f -> { drawCircle(Color(0xFFE5B800), s * .35f, o); repeat(3) { k -> drawArc(Color.Black, k * 120f - 90f - 30f, 60f, true, Offset(o.x - s * .3f, o.y - s * .3f), Size(s * .6f, s * .6f)) }; drawCircle(Color(0xFFE5B800), s * .08f, o) }
                r < .45f -> drawPath(Path().apply { moveTo(o.x - s * .6f, o.y); lineTo(o.x - s * .2f, o.y - s * .15f); lineTo(o.x, o.y + s * .1f); lineTo(o.x + s * .3f, o.y - s * .1f); lineTo(o.x + s * .6f, o.y + s * .05f) }, ink.copy(alpha = .4f), style = Stroke(1.5f * d))
                else -> drawCircle(Color(0xFF7D7A5C).copy(alpha = .5f), s * .2f, o)
            }
            else -> tree(o, s * .7f, green.copy(alpha = .6f), trunk)
        }
    }

    /** The sea along the bottom (a book with a port or the sea) with a shore, waves and boats; returns the shore line. */
    fun DrawScope.sea(w: Float, worldH: Float, d: Float, water: Color, ink: Color): Float {
        val top = worldH - 90f * d
        val shore = Path().apply {
            moveTo(-10f, top)
            var x = 0f; var k = 0
            while (x < w + 40f) { val nx = x + 46f * d; quadraticTo(x + 23f * d, top + (if (k % 2 == 0) -14f else 12f) * d * (.6f + h("sh", k)), nx, top + (h("sy", k) - .5f) * 16f * d); x = nx; k++ }
            lineTo(w + 20f, worldH + 20f); lineTo(-10f, worldH + 20f); close()
        }
        drawPath(shore, water.copy(alpha = .9f))
        drawPath(shore, ink.copy(alpha = .35f), style = Stroke(1.5f * d))
        repeat(10) { k -> waves(Offset(w * h("wx", k), top + 26f * d + (worldH - top - 30f * d) * h("wy", k)), 8f * d, Color.White.copy(alpha = .6f)) }
        repeat(2) { k -> boat(Offset(w * (.25f + .45f * k + .1f * h("bx", k)), top + 40f * d + 20f * d * h("by", k)), 22f * d, Color(0xFF6D4C41), Color(0xFFF5EBDD)) }
        return top
    }

    /** A sea serpent for the fantasy sea. */
    fun DrawScope.serpent(o: Offset, d: Float, c: Color) {
        repeat(3) { k -> drawArc(c, 180f, 180f, false, Offset(o.x + k * 22f * d, o.y - 10f * d), Size(18f * d, 18f * d), style = Stroke(5f * d, cap = StrokeCap.Round)) }
        drawCircle(c, 6f * d, Offset(o.x + 72f * d, o.y - 4f * d))
    }

    /** Old stains on the paper of the old styles. */
    fun DrawScope.stains(w: Float, worldH: Float, d: Float, ink: Color) = repeat(6) { k ->
        val c = Offset(w * h("st", k), worldH * h("sv", k)); val r = (40f + 60f * h("sr", k)) * d
        drawCircle(Brush.radialGradient(listOf(ink.copy(alpha = .07f), Color.Transparent), c, r), r, c)
    }

    /** The frame of an old map: a double line and corner ornaments, on the screen (not moving with the map). */
    fun DrawScope.frame(ink: Color, d: Float) {
        val i1 = 6f * d; val i2 = 11f * d
        drawRect(ink.copy(alpha = .55f), Offset(i1, i1), Size(size.width - 2 * i1, size.height - 2 * i1), style = Stroke(2f * d))
        drawRect(ink.copy(alpha = .35f), Offset(i2, i2), Size(size.width - 2 * i2, size.height - 2 * i2), style = Stroke(1f * d, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f * d, 4f * d))))
        listOf(Offset(i1, i1), Offset(size.width - i1, i1), Offset(i1, size.height - i1), Offset(size.width - i1, size.height - i1)).forEach { c ->
            drawCircle(ink.copy(alpha = .55f), 5f * d, c); drawCircle(ink.copy(alpha = .3f), 9f * d, c, style = Stroke(1f * d))
        }
    }

    /** An eight-point wind rose with N. */
    fun DrawScope.windRose(c: Offset, r: Float, ink: Color, accent: Color, paper: Color) {
        drawCircle(paper.copy(alpha = .75f), r * 1.15f, c)
        drawCircle(ink.copy(alpha = .5f), r * 1.05f, c, style = Stroke(r * .06f))
        for (k in 0 until 8) {
            val a = k * PI / 4 - PI / 2
            val len = if (k % 2 == 0) r else r * .6f
            val tip = Offset(c.x + cos(a).toFloat() * len, c.y + sin(a).toFloat() * len)
            val l = Offset(c.x + cos(a - PI / 2).toFloat() * r * .14f, c.y + sin(a - PI / 2).toFloat() * r * .14f)
            val rr = Offset(c.x + cos(a + PI / 2).toFloat() * r * .14f, c.y + sin(a + PI / 2).toFloat() * r * .14f)
            drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(l.x, l.y); lineTo(c.x, c.y); close() }, if (k == 0) accent else ink.copy(alpha = .8f))
            drawPath(Path().apply { moveTo(tip.x, tip.y); lineTo(rr.x, rr.y); lineTo(c.x, c.y); close() }, if (k == 0) accent.copy(alpha = .6f) else ink.copy(alpha = .35f))
        }
        drawCircle(paper, r * .1f, c)
    }

    /** A scale bar: «three days on foot» in the old styles, a plain bar in the new ones. */
    fun DrawScope.scaleBar(o: Offset, d: Float, ink: Color) {
        val seg = 18f * d
        repeat(4) { k -> drawRect(if (k % 2 == 0) ink.copy(alpha = .75f) else ink.copy(alpha = .15f), Offset(o.x + k * seg, o.y), Size(seg, 4f * d)) }
        drawRect(ink.copy(alpha = .6f), Offset(o.x, o.y), Size(seg * 4, 4f * d), style = Stroke(1f * d))
    }

    /** The cartouche behind the title: a scroll with curled ends. */
    fun DrawScope.cartouche(r: Rect, paper: Color, ink: Color, d: Float) {
        drawRoundRect(paper.copy(alpha = .92f), r.topLeft, r.size, CornerRadius(6f * d))
        drawRoundRect(ink.copy(alpha = .55f), r.topLeft, r.size, CornerRadius(6f * d), style = Stroke(1.5f * d))
        listOf(r.centerLeft, r.centerRight).forEach { c -> drawCircle(paper, 7f * d, c); drawCircle(ink.copy(alpha = .55f), 7f * d, c, style = Stroke(1.5f * d)); drawCircle(ink.copy(alpha = .4f), 3f * d, c) }
    }
}
