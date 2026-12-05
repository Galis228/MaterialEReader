@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
package io.github.galis228.materialereader.ui.ai

import io.github.galis228.materialereader.ui.foldContains
import android.content.ContentValues
import android.graphics.Bitmap
import android.provider.MediaStore
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.IPerson
import io.github.galis228.materialereader.ai.IRel
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.ai.IntelRepo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.*

/** Relation kinds: name, color, dash. */
internal val REL_TYPES = linkedMapOf(
    "family" to Triple("Родство", Color(0xFF5F6B7A), null as FloatArray?),
    "love" to Triple("Любовь", Color(0xFFC2185B), null),
    "friend" to Triple("Дружба", Color(0xFF2E7D32), floatArrayOf(18f, 12f)),
    "enemy" to Triple("Вражда", Color(0xFFC62828), floatArrayOf(6f, 14f)),
    "other" to Triple("Служба и прочее", Color(0xFF8A7F96), floatArrayOf(3f, 12f)),
)

@Composable
fun CharacterMapScreen(bookId: String, focus: String?, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val bc = rememberBookCtx(bookId)
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val look = rememberLook("map")
    ToolScaffold("Персонажи", bc?.let { "«${it.entry.title}» · ${it.intel.people.size} перс." } ?: "", "tool-map", onBack, actions = { LookButton("map", bookId) }) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { androidx.compose.material3.LoadingIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.people.isEmpty()) { IntelEmpty(bookId, "Карта появится, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        var t by rememberMoment(bookId, intel)
        var center by rememberSaveable(bookId) { mutableStateOf(focus?.let { intel.person(it)?.name } ?: mainHero(intel, Int.MAX_VALUE)?.name ?: intel.people.values.maxByOrNull { it.mentions }!!.name) }
        LaunchedEffect(focus) { focus?.let { f -> intel.person(f)?.let { center = it.name; tab = 0 } } }
        var full by rememberSaveable { mutableStateOf(false) }
        val body: @Composable ColumnScope.() -> Unit = if (look > 0) ({
            // «Досье», «Стороны», «Действующие лица»: the moment and the search stay, the rest is the look's own
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MomentChip(intel, t, { t = it }, Modifier.weight(1f))
                PersonSearch(intel, t) { center = it }
                IconButton(onClick = { full = !full }) { Icon(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (full) "Свернуть" else "Во весь экран") }
            }
            Box(Modifier.weight(1f)) {
                PeopleLookBody(look, bookId, intel, t, center, { n -> center = n }, onOpenAt, onOpenTool)
            }
        }) else ({
            PrimaryTabRow(selectedTabIndex = tab) {
                listOf("Связи", if (intel.groupsMode) "Группы" else "Семьи", "Список").forEachIndexed { i, s -> Tab(tab == i, { tab = i }, text = { Text(s) }) }
            }
            val goFocus: (String) -> Unit = { center = it; tab = 0 }
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                MomentChip(intel, t, { t = it }, Modifier.weight(1f))
                PersonSearch(intel, t, goFocus)
                IconButton(onClick = { full = !full }) { Icon(if (full) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, if (full) "Свернуть" else "Во весь экран") }
            }
            when (tab) {
                0 -> FocusView(bookId, intel, t, center, { center = it }, onOpenAt)
                1 -> FamiliesView(bookId, intel, t, goFocus)
                else -> PeopleList(bookId, intel, t, goFocus)
            }
        })
        if (full) androidx.compose.ui.window.Dialog({ full = false }, androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) { Column(Modifier.fillMaxSize().systemBarsPadding()) { body() } }
        } else body()
    }
}

/** «Связи» drawn for the look previews. */
@Composable
internal fun FocusPreview(bookId: String, intel: Intel, t: Int, onOpenAt: (Int) -> Unit) {
    val c = remember(intel, t) { mainHero(intel, t)?.name ?: "" }
    Column(Modifier.fillMaxSize()) { FocusView(bookId, intel, t, c, {}, onOpenAt) }
}

/** A magnifier that finds a hero by any of their names and puts them in the middle. */
@Composable
private fun PersonSearch(intel: Intel, t: Int, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var q by remember { mutableStateOf("") }
    Box {
        IconButton(onClick = { open = true }) { Icon(Icons.Rounded.Search, "Найти героя") }
        DropdownMenu(open, { open = false; q = "" }) {
            OutlinedTextField(q, { q = it }, Modifier.padding(12.dp, 4.dp).width(260.dp), singleLine = true, placeholder = { Text("Имя или прозвище") }, leadingIcon = { Icon(Icons.Rounded.Search, null) })
            val found = intel.people.values.filter { alive(it, t) && q.isNotBlank() && (foldContains(it.name, q.trim()) || it.aliases.any { a -> foldContains(a, q.trim()) }) }
                .sortedByDescending { it.mentions }.take(8)
            found.forEach { p -> DropdownMenuItem(text = { Column { Text(p.name); if (p.about.isNotBlank()) Text(p.about, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
                leadingIcon = { Avatar(p.name, groupColor(p.group), 24) }, onClick = { open = false; q = ""; onPick(p.name) }) }
            if (q.isNotBlank() && found.isEmpty()) Text("Никого не нашлось", Modifier.padding(16.dp, 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun alive(p: IPerson, t: Int) = p.first <= t

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.FocusView(bookId: String, intel: Intel, t: Int, center: String, onCenter: (String) -> Unit, onOpenAt: (Int) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { IntelRepo.get(ctx) }
    var typesOn by remember { mutableStateOf(REL_TYPES.keys.toSet()) }
    var pathMode by remember { mutableStateOf(false) }
    var pathPick by remember { mutableStateOf(listOf<String>()) }
    var path by remember { mutableStateOf<List<String>?>(null) }
    var portraits by remember { mutableStateOf(false) }
    var edge by remember { mutableStateOf<IRel?>(null) }
    var panel by remember { mutableStateOf<String?>(null) }
    var fix by remember { mutableStateOf<String?>(null) }
    var personSheet by remember { mutableStateOf(false) }
    val rels = remember(intel, t, typesOn) { intel.relsAt(t).filter { it.type in typesOn } }
    val nb = remember(rels) { rels.flatMap { listOf(it.a to it, it.b to it) }.groupBy({ it.first }, { it.second }) }
    fun neighbours(n: String) = nb[n].orEmpty().map { if (it.a == n) it.b else it.a }.distinct()
    val maxM = remember(intel) { intel.people.values.maxOf { it.mentions }.coerceAtLeast(1) }
    if (intel.rels.isEmpty()) {
        // one lonely circle says nothing: say what happened and offer to read again
        Card(Modifier.fillMaxWidth().padding(16.dp)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("ИИ не нашёл связей между героями", style = MaterialTheme.typography.titleMedium)
                Text("Так бывает, если модель ответила неполно. Можно перечитать книгу до твоего места — связи соберутся заново.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Button(onClick = { scope.launch { repo.reread(bookId, repo.bookModel(bookId), intel.readTo) } }) { Text("Перечитать") }
            }
        }
        return
    }

    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(REL_TYPES.toList()) { (k, v) ->
            FilterChip(selected = k in typesOn, onClick = { typesOn = if (k in typesOn && typesOn.size > 1) typesOn - k else typesOn + k },
                label = { Text(v.first) }, leadingIcon = { Box(Modifier.width(16.dp).height(3.dp).background(v.second)) })
        }
    }
    // layout: the centre, its ties in a ring, ties of ties further out (or a path across the middle)
    val target = remember(intel, t, center, rels, path) {
        val pos = HashMap<String, Triple<Float, Float, Int>>() // x,y in -1..1, level
        val c = center.takeIf { intel.people[it]?.let { p -> alive(p, t) } == true } ?: mainHero(intel, t)?.name?.takeIf { n -> intel.people[n]?.let { alive(it, t) } == true } ?: intel.people.values.filter { alive(it, t) }.maxByOrNull { it.mentions }?.name ?: center
        val p = path
        if (p != null) {
            p.forEachIndexed { i, n -> pos[n] = Triple(-0.78f + 1.56f * (if (p.size == 1) .5f else i / (p.size - 1f)), if (i % 2 == 0) -0.18f else 0.18f, if (i == 0 || i == p.lastIndex) 0 else 1) }
        } else {
            pos[c] = Triple(0f, 0f, 0)
            // no more than 8 around the centre, the most important first; the rest of the ties and ties of ties further out
            val direct = neighbours(c).filter { intel.people[it] != null }
                .sortedWith(compareBy<String> { intel.people[it]?.minor == true }.thenByDescending { intel.people[it]?.mentions ?: 0 })
            val ring = direct.take(8)
            ring.forEachIndexed { i, n -> val a = 2 * PI * i / ring.size - PI / 2; pos[n] = Triple(0.58f * cos(a).toFloat(), 0.58f * sin(a).toFloat(), 1) }
            val far = (direct.drop(8) + ring.flatMap { neighbours(it) }).distinct()
                .filter { it != c && it !in ring && intel.people[it]?.minor != true }.sortedByDescending { intel.people[it]?.mentions ?: 0 }.take(10)
            far.forEachIndexed { i, n -> val a = 2 * PI * i / maxOf(1, far.size) - PI / 2 + PI / maxOf(1, far.size); pos[n] = Triple(0.97f * cos(a).toFloat(), 0.97f * sin(a).toFloat(), 2) }
        }
        pos to c
    }
    val (posMap, centreName) = target
    // smooth flight from the old layout to the new one
    val anim = remember { Animatable(1f) }
    var from by remember { mutableStateOf<Map<String, Triple<Float, Float, Int>>>(posMap) }
    var to by remember { mutableStateOf<Map<String, Triple<Float, Float, Int>>>(posMap) }
    LaunchedEffect(posMap) { from = interpolate(from, to, anim.value); to = posMap; anim.snapTo(0f); anim.animateTo(1f, tween(650, easing = androidx.compose.animation.core.FastOutSlowInEasing)) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val measurer = rememberTextMeasurer()
    val cs = MaterialTheme.colorScheme
    val layer = rememberGraphicsLayer()

    Box(Modifier.weight(1f).fillMaxWidth()) {
        Canvas(
            Modifier.fillMaxSize().clipToBounds()
                .drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                .pointerInput(Unit) { detectTransformGestures { _, p, z, _ -> zoom = (zoom * z).coerceIn(.5f, 3f); pan += p } }
                .pointerInput(posMap, zoom, pan, rels) {
                    fun screen(x: Float, y: Float): Offset { val r = mapRadius(size.width.toFloat(), size.height.toFloat()); return Offset(size.width / 2f - 20.dp.toPx() + (x * r) * zoom + pan.x, size.height / 2f + (y * r) * zoom + pan.y) }
                    detectTapGestures(onDoubleTap = { zoom = 1f; pan = Offset.Zero }, onLongPress = { tap ->
                        val now = interpolate(from, to, 1f)
                        now.entries.minByOrNull { (_, v) -> (screen(v.first, v.second) - tap).getDistance() }
                            ?.takeIf { (_, v) -> (screen(v.first, v.second) - tap).getDistance() < 34.dp.toPx() }?.let { fix = it.key }
                    }) { tap ->
                        val now = interpolate(from, to, 1f)
                        val hit = now.entries.minByOrNull { (_, v) -> (screen(v.first, v.second) - tap).getDistance() }
                        if (hit != null && (screen(hit.value.first, hit.value.second) - tap).getDistance() < 34.dp.toPx()) {
                            if (pathMode) {
                                val pick = (pathPick + hit.key).distinct()
                                if (pick.size == 2) { path = bfs(pick[0], pick[1]) { neighbours(it) }; if (path == null) io.github.galis228.materialereader.ui.ai.toast(ctx, "Пока не связаны"); pathPick = emptyList() } else pathPick = pick
                            } else if (hit.key == centreName) personSheet = true else { panel = null; onCenter(hit.key) }
                            return@detectTapGestures
                        }
                        // a tie: the nearest line within reach
                        val e = rels.filter { it.a in now && it.b in now }.minByOrNull { r -> segDist(tap, screen(now[r.a]!!.first, now[r.a]!!.second), screen(now[r.b]!!.first, now[r.b]!!.second)) }
                        if (e != null && segDist(tap, screen(now[e.a]!!.first, now[e.a]!!.second), screen(now[e.b]!!.first, now[e.b]!!.second)) < 18.dp.toPx()) edge = e
                    }
                },
        ) {
            val r = mapRadius(size.width, size.height)
            val cur = interpolate(from, to, anim.value)
            fun sp(n: String): Offset? = cur[n]?.let { Offset(size.width / 2f - 20.dp.toPx() + it.first * r * zoom + pan.x, size.height / 2f + it.second * r * zoom + pan.y) }
            val pathPairs = path?.zipWithNext()?.map { setOf(it.first, it.second) }.orEmpty()
            val shown = rels.filter { it.a in cur && it.b in cur }
            // «new» only means something when few ties are new
            val freshOn = shown.count { it.from == t } <= shown.size * .4f
            val taken = ArrayList<androidx.compose.ui.geometry.Rect>()
            fun free(rc: androidx.compose.ui.geometry.Rect) = taken.none { it.overlaps(rc) }
            val labels = ArrayList<Triple<androidx.compose.ui.text.TextLayoutResult, Offset, Boolean>>()
            shown.forEach { e ->
                val a = sp(e.a) ?: return@forEach; val b = sp(e.b) ?: return@forEach
                val lv = maxOf(cur[e.a]!!.third, cur[e.b]!!.third)
                val (_, col, dash) = REL_TYPES[e.type] ?: REL_TYPES["other"]!!
                val inPath = setOf(e.a, e.b) in pathPairs
                drawLine(col, a, b,
                    strokeWidth = (if (inPath || edge == e) 4.5f else if (lv >= 2) 1.4f else 2.6f).dp.toPx(),
                    alpha = if (path != null) (if (inPath) 1f else .08f) else if (lv >= 2) .3f else .8f,
                    pathEffect = dash?.let { PathEffect.dashPathEffect(it.map { d -> d * density / 2 }.toFloatArray()) })
                val touchesCentre = e.a == centreName || e.b == centreName
                if (freshOn && e.from == t && t > 0 && path == null && lv <= 1) drawCircle(Color(0xFFE8710A), 4.dp.toPx(), a + (b - a) * .5f)
                if ((lv <= 1 && touchesCentre && path == null) || inPath || edge == e) {
                    // worded from the centre's side, near the other end so labels don't pile up in the middle
                    val viewer = if (path != null) path!!.firstOrNull { it == e.a || it == e.b } ?: e.a else if (touchesCentre) centreName else e.a
                    val word = seen(intel, e, viewer).second
                    val near = if (e.a == viewer) b else a
                    val at = (if (viewer == e.a) a else b) + (near - (if (viewer == e.a) a else b)) * (if (path != null) .5f else .62f)
                    labels += Triple(measurer.measure(word, TextStyle(fontSize = 10.sp, color = cs.onSurfaceVariant)), at, edge == e || inPath)
                }
            }
            cur.forEach { (n, v) ->
                val p = intel.people[n] ?: return@forEach
                val o = sp(n) ?: return@forEach
                val m = p.mentions.toFloat() / maxM
                val rad = when (v.third) { 0 -> 26f + 12 * m; 1 -> 13f + 12 * m; else -> 6f + 5 * m }.dp.toPx() * zoom.coerceIn(.7f, 1.4f)
                val col = groupColor(p.group)
                val alpha = if (path != null && n !in path!!) .35f else if (v.third >= 2) .75f else 1f
                if (v.third == 0) drawCircle(cs.primaryContainer, rad + 6.dp.toPx(), o, alpha)
                if (n in pathPick) drawCircle(Color(0xFFE8710A), rad + 5.dp.toPx(), o, style = Stroke(3.dp.toPx()))
                drawCircle(col, rad, o, alpha)
                if (portraits && v.third <= 1) {
                    drawCircle(Color(0xFFF2D6C2), rad * .38f, o + Offset(0f, -rad * .12f), alpha)
                    drawArc(Color.White.copy(alpha = .9f * alpha), 180f, 180f, true, topLeft = o + Offset(-rad * .62f, rad * .32f), size = androidx.compose.ui.geometry.Size(rad * 1.24f, rad * 1.1f))
                } else if (v.third <= 1) {
                    val tl = measurer.measure(initials(n), TextStyle(fontSize = (rad / density * .62f).sp, color = Color.White, fontWeight = FontWeight.Bold))
                    drawText(tl, topLeft = o - Offset(tl.size.width / 2f, tl.size.height / 2f), alpha = alpha)
                }
                if (freshOn && p.first == t && t > 0 && v.third <= 1) drawCircle(Color(0xFFE8710A), rad + 3.5f.dp.toPx(), o, style = Stroke(2.5f.dp.toPx()))
                taken += androidx.compose.ui.geometry.Rect(o.x - rad, o.y - rad, o.x + rad, o.y + rad)
            }
            // names: inside the canvas, never on top of each other (a long one is shortened to the first name)
            cur.entries.sortedBy { it.value.third }.forEach { (n, v) ->
                val p = intel.people[n] ?: return@forEach
                val o = sp(n) ?: return@forEach
                val m = p.mentions.toFloat() / maxM
                val rad = when (v.third) { 0 -> 26f + 12 * m; 1 -> 13f + 12 * m; else -> 6f + 5 * m }.dp.toPx() * zoom.coerceIn(.7f, 1.4f)
                val style = TextStyle(fontSize = if (v.third == 0) 14.sp else if (v.third == 1) 11.sp else 9.sp, fontWeight = if (v.third <= 1) FontWeight.SemiBold else FontWeight.Normal, color = cs.onSurface)
                for (text in listOf(n, n.substringBefore(' '))) {
                    val nl = measurer.measure(text, style)
                    val x = (o.x - nl.size.width / 2f).coerceIn(2f, maxOf(2f, size.width - nl.size.width - 2f))
                    val rc = androidx.compose.ui.geometry.Rect(x, o.y + rad + 2.dp.toPx(), x + nl.size.width, o.y + rad + 2.dp.toPx() + nl.size.height)
                    if (free(rc) || v.third == 0) {
                        taken += rc
                        drawText(nl, topLeft = rc.topLeft, alpha = if (path != null && n !in path!!) .35f else if (v.third >= 2) .75f else 1f)
                        break
                    }
                }
            }
            labels.sortedByDescending { it.third }.forEach { (tl, at, must) ->
                val rc = androidx.compose.ui.geometry.Rect(at.x - tl.size.width / 2f - 3, at.y - tl.size.height / 2f, at.x + tl.size.width / 2f + 3, at.y + tl.size.height / 2f)
                if (!must && !free(rc)) return@forEach
                taken += rc
                drawRoundRect(cs.surface.copy(alpha = .9f), rc.topLeft, rc.size, androidx.compose.ui.geometry.CornerRadius(6f))
                drawText(tl, topLeft = Offset(rc.left + 3, rc.top))
            }
        }
        val newcomers = remember(intel, t) { if (t == 0) emptyList() else intel.people.values.filter { it.first == t && !it.minor }.sortedByDescending { it.mentions } }
        if (newcomers.isNotEmpty() && path == null) {
            val pulse by androidx.compose.animation.core.rememberInfiniteTransition(label = "new").animateFloat(.55f, 1f,
                androidx.compose.animation.core.infiniteRepeatable(tween(900), androidx.compose.animation.core.RepeatMode.Reverse), label = "a")
            var k by remember(t) { mutableIntStateOf(0) }
            Surface(onClick = { onCenter(newcomers[k % newcomers.size].name); k++ }, Modifier.align(Alignment.TopStart).padding(10.dp).graphicsLayer { alpha = pulse },
                shape = RoundedCornerShape(50), color = Color(0xFFE8710A)) {
                Text("+${newcomers.size} ${if (newcomers.size == 1) "новый" else "новых"}", Modifier.padding(12.dp, 6.dp), color = Color.White, style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(Modifier.align(Alignment.TopEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallFloatingActionButton(onClick = { zoom = (zoom * 1.25f).coerceAtMost(3f) }) { Icon(Icons.Rounded.Add, "Приблизить") }
            SmallFloatingActionButton(onClick = { zoom = (zoom / 1.25f).coerceAtLeast(.5f) }) { Icon(Icons.Rounded.Remove, "Отдалить") }
            SmallFloatingActionButton(onClick = { zoom = 1f; pan = Offset.Zero }) { Icon(Icons.Rounded.CenterFocusStrong, "Вернуть") }
            SmallFloatingActionButton(onClick = { pathMode = !pathMode; path = null; pathPick = emptyList(); if (pathMode) toast(ctx, "Тапни двух персонажей") },
                containerColor = if (pathMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer) { Icon(Icons.Rounded.Route, "Путь между двумя") }
            SmallFloatingActionButton(onClick = { portraits = !portraits }) { Icon(if (portraits) Icons.Rounded.Face else Icons.Rounded.FaceRetouchingOff, "Портреты") }
            SmallFloatingActionButton(onClick = {
                scope.launch {
                    val ok = runCatching { saveImage(ctx, layer.toImageBitmap().asAndroidBitmap(), "karta-personazhey") }.isSuccess
                    toast(ctx, if (ok) "Карта сохранена в «Изображения»" else "Не удалось сохранить")
                }
            }) { Icon(Icons.Rounded.Download, "Сохранить картинкой") }
        }
    }
    // the info card: the centre or the path
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).heightIn(max = 190.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
            val pth = path
            if (pathMode && pth == null) { Text(if (pathPick.isEmpty()) "Путь: тапни первого персонажа, потом второго." else "Первый: ${pathPick[0]}. Теперь второго.") }
            else if (pth != null) {
                Text("Как связаны · шагов: ${pth.size - 1}", style = MaterialTheme.typography.labelMedium)
                Text(pth.zipWithNext().joinToString("\n") { (a, b) -> "${b.substringBefore(' ')} — " + (rels.firstOrNull { r -> setOf(r.a, r.b) == setOf(a, b) }?.let { seen(intel, it, a).second } ?: "") + " для ${a.substringBefore(' ')}" }, style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { path = null; pathMode = false }) { Text("Готово") }
            } else intel.people[centreName]?.let { p ->
                Row(Modifier.fillMaxWidth().clickableNoRipple { personSheet = true }, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text(p.about, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Rounded.ExpandLess, "Подробнее")
                }
            }
        }
    }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 12.dp)) {
        items(intel.people.values.filter { alive(it, t) && it.name != centreName && !it.minor }.sortedByDescending { it.mentions }.take(40), key = { it.name }) { p ->
            AssistChip(onClick = { onCenter(p.name) }, label = { Text(p.name) }, leadingIcon = { Avatar(p.name, groupColor(p.group), 22) })
        }
    }
    edge?.let { e -> RelSheet(bookId, intel, e, onCenter = { edge = null; onCenter(it) }) { edge = null } }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
    if (personSheet) intel.people[centreName]?.let { p ->
        CloseableSheet({ personSheet = false; panel = null }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(p.name, groupColor(p.group), 44)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                }
                IconButton(onClick = { personSheet = false; fix = p.name }) { Icon(Icons.Rounded.Edit, "Исправить") }
            }
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(buildString { append(p.group.ifBlank { "—" }); append(" · связей: ${neighbours(p.name).size} · упоминаний: ${p.mentions}") }, style = MaterialTheme.typography.labelMedium, color = groupColor(p.group))
                Text(p.about, style = MaterialTheme.typography.bodyMedium)
                if (p.aliases.isNotEmpty()) Text("Он же: " + p.aliases.take(5).joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (p.note.isNotBlank() && panel != "note") Text("✎ " + p.note, Modifier.padding(top = 4.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFFFF4D6)).padding(6.dp), style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("who" to "Напомни, кто это", "where" to "Где появлялся", "note" to "Заметка").forEach { (k, l) ->
                        FilterChip(panel == k, { panel = if (panel == k) null else k }, label = { Text(l) })
                    }
                }
                when (panel) {
                    "who" -> Text(p.scene.ifBlank { intel.recaps[p.first]?.line ?: "Сцена появления не записана." } + "  · " + (intel.units.getOrNull(p.first)?.title ?: ""), style = MaterialTheme.typography.bodyMedium)
                    "where" -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        p.units.filter { it in 0..t }.sorted().take(20).forEach { u -> AssistChip(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, label = { Text(intel.units.getOrNull(u)?.title?.take(24) ?: "") }) }
                    }
                    "note" -> {
                        var text by remember(p.name) { mutableStateOf(p.note) }
                        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), placeholder = { Text("Твоя заметка о персонаже") })
                        TextButton(onClick = { scope.launch { repo.edit(bookId) { it.people[p.name]?.note = text.trim() } }; panel = null }) { Text("Сохранить") }
                    }
                }
            
                Text("Связи", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelLarge)
                tiesOf(intel, p.name, rels).forEach { (o, w) ->
                    Row(Modifier.fillMaxWidth().clickableNoRipple { personSheet = false; onCenter(o) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(o, groupColor(intel.people[o]?.group ?: ""), 26); Text(o, Modifier.padding(start = 10.dp).weight(1f)); Text(w, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun RelSheet(bookId: String, intel: Intel, e: IRel, onCenter: (String) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var fix by remember { mutableStateOf(false) }
    CloseableSheet(onDismiss) {
        val pa = intel.people[e.a]; val pb = intel.people[e.b]
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Avatar(e.a, groupColor(pa?.group ?: "")); Text(e.a, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, false), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("и"); Avatar(e.b, groupColor(pb?.group ?: "")); Text(e.b, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, false), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        val (label, col, _) = REL_TYPES[e.type] ?: REL_TYPES["other"]!!
        if (!fix) {
            // both sides, worded by the app: «Джованни — отец Эцио», «Эцио — сын Джованни»
            val (_, wb) = seen(intel, e, e.a); val (_, wa) = seen(intel, e, e.b)
            Column(Modifier.padding(top = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(shape = RoundedCornerShape(10.dp), color = col.copy(alpha = .15f)) { Text("${e.b.substringBefore(' ')} — $wb для ${e.a.substringBefore(' ')}", Modifier.padding(10.dp, 6.dp), color = col, fontWeight = FontWeight.SemiBold) }
                if (wa != wb) Surface(shape = RoundedCornerShape(10.dp), color = col.copy(alpha = .08f)) { Text("${e.a.substringBefore(' ')} — $wa для ${e.b.substringBefore(' ')}", Modifier.padding(10.dp, 6.dp), color = col) }
            }
            Text("$label · с части «${intel.units.getOrNull(e.from)?.title ?: "раньше"}»" + (e.until?.let { " по «${intel.units.getOrNull(it - 1)?.title}»" } ?: ""), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            val ga = pa?.group.orEmpty(); val gb = pb?.group.orEmpty()
            if (ga.isNotBlank() || gb.isNotBlank()) Text(if (ga == gb) "Оба — $ga." else "Связь между: ${ga.ifBlank { "без семьи" }} и ${gb.ifBlank { "без семьи" }}.", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = { onCenter(e.b) }) { Text("В центр: ${e.b.substringBefore(' ')}") }
                OutlinedButton(onClick = { fix = true }) { Text("Исправить") }
            }
        } else {
            var kind by remember { mutableStateOf(e.kind.ifBlank { "other" }) }
            var swap by remember { mutableStateOf(false) }
            val x = if (swap) e.b else e.a; val y = if (swap) e.a else e.b
            Text("ИИ ошибся? Выбери, кем приходится — карта запомнит твою версию.", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${y.substringBefore(' ')} для ${x.substringBefore(' ')} —", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                IconButton(onClick = { swap = !swap }) { Icon(Icons.Rounded.SwapHoriz, "Поменять местами") }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                io.github.galis228.materialereader.ai.IntelRules.KINDS.keys.filter { it != "other" }.forEach { k ->
                    val w = io.github.galis228.materialereader.ai.IntelRules.word(k, intel.people[y]?.sex ?: "") ?: k
                    FilterChip(kind == k, { kind = k }, label = { Text(w) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        IntelRepo.get(ctx).edit(bookId) { i ->
                            i.rels.firstOrNull { it.a == e.a && it.b == e.b && it.from == e.from && it.kind == e.kind }?.let {
                                it.a = x; it.b = y; it.kind = kind; it.type = io.github.galis228.materialereader.ai.IntelRules.styleOf(kind); it.label = ""; it.mine = true
                            }
                        }
                    }
                    onDismiss()
                }) { Text("Сохранить") }
                OutlinedButton(onClick = {
                    scope.launch { IntelRepo.get(ctx).edit(bookId) { i -> i.rels.removeAll { it.a == e.a && it.b == e.b && it.from == e.from && it.kind == e.kind } } }
                    onDismiss()
                }) { Text("Связи нет") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun FamiliesView(bookId: String, intel: Intel, t: Int, onPick: (String) -> Unit) {
    val rels = remember(intel, t) { intel.relsAt(t) }
    val people = intel.people.values.filter { alive(it, t) }
    // real families first (two or more people), then everyone without one, then the episodic folk folded away
    val families = people.filter { !it.minor && it.group.isNotBlank() }.groupBy { it.group }.toList()
        .sortedWith(compareByDescending<Pair<String, List<io.github.galis228.materialereader.ai.IPerson>>> { it.second.size >= 2 }.thenByDescending { it.second.sumOf { p -> p.mentions } })
    val rest = people.filter { !it.minor && it.group.isBlank() }
    val minor = people.filter { it.minor && !it.cameo }
    val cameos = people.filter { it.cameo }
    var showCameos by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<String?>(null) }
    var showMinor by remember { mutableStateOf(false) }
    var fix by remember { mutableStateOf<String?>(null) }
    @Composable
    fun Card(title: String, members: List<io.github.galis228.materialereader.ai.IPerson>, col: Color, key: String) {
        val names = members.map { it.name }.toSet()
        val out = rels.filter { (it.a in names) != (it.b in names) }
        val inside = rels.filter { it.a in names && it.b in names }
        Surface(onClick = { open = if (open == key) null else key }, shape = RoundedCornerShape(20.dp), color = col.copy(alpha = .08f), border = androidx.compose.foundation.BorderStroke(2.dp, col)) {
            Column(Modifier.padding(12.dp).animateContentSize()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = col, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${members.size} · связей наружу: ${out.size}", style = MaterialTheme.typography.labelSmall)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    members.sortedByDescending { it.mentions }.forEach { p ->
                        Surface(shape = RoundedCornerShape(8.dp), border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.padding(vertical = 3.dp).combinedClickable(onClick = { onPick(p.name) }, onLongClick = { fix = p.name })) {
                            Row(Modifier.padding(6.dp, 4.dp), verticalAlignment = Alignment.CenterVertically) { Avatar(p.name, groupColor(p.group), 22); Text("  " + p.name, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                }
                if (open == key) {
                    // ties inside the family, worded from the elder side, and ties to other families
                    inside.forEach { r -> val (o, w) = seen(intel, r, r.a); Text("${r.a.substringBefore(' ')}: ${o.substringBefore(' ')} — $w", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp)) }
                    out.forEach { r ->
                        val mine = if (r.a in names) r.a else r.b
                        val (o, w) = seen(intel, r, mine)
                        val og = intel.people[o]?.group?.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""
                        Text("${mine.substringBefore(' ')}: $o$og — $w", style = MaterialTheme.typography.bodySmall,
                            color = REL_TYPES[r.type]?.second ?: Color.Gray, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (inside.isEmpty() && out.isEmpty()) Text("Связей пока нет", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { Text("Долгое нажатие на имя — исправить семью или склеить двоих", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(families, key = { "f" + it.first }) { (g, m) -> Box(Modifier.animateItem()) { Card(g, m, groupColor(g), "f$g") } }
        if (rest.isNotEmpty()) item(key = "rest") { Box(Modifier.animateItem()) { Card("Без семьи", rest, groupColor(""), "rest") } }
        if (minor.isNotEmpty()) item(key = "minor") {
            Column(Modifier.animateItem()) {
                TextButton(onClick = { showMinor = !showMinor }) { Text((if (showMinor) "Скрыть" else "Показать") + " эпизодических · ${minor.size}") }
                if (showMinor) Card("Эпизодические", minor, Color(0xFF9E9AA5), "minor")
            }
        }
        // real or famous people the book only mentions (Сартр, Хуфу) — not characters of the story
        if (cameos.isNotEmpty()) item(key = "cameos") {
            Column(Modifier.animateItem()) {
                TextButton(onClick = { showCameos = !showCameos }) { Text((if (showCameos) "Скрыть" else "Показать") + " упомянутых · ${cameos.size}") }
                if (showCameos) Card("Упоминаются", cameos, Color(0xFF8C8577), "cameos")
            }
        }
    }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PeopleList(bookId: String, intel: Intel, t: Int, onPick: (String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf("main") }
    var fix by remember { mutableStateOf<String?>(null) }
    val rels = remember(intel, t) { intel.relsAt(t) }
    val people = intel.people.values.filter { alive(it, t) }
    val maxM = people.maxOfOrNull { it.mentions }?.coerceAtLeast(1) ?: 1
    val groups = people.filter { !it.minor && it.group.isNotBlank() }.groupingBy { it.group }.eachCount().filter { it.value >= 2 }.keys.toList()
    val shown = people.filter {
        when (filter) {
            "all" -> !it.minor; "main" -> !it.minor && (it.mentions >= maxM / 6 || people.size < 12); "new" -> it.first == t && !it.minor
            "minor" -> it.minor && !it.cameo; "cameo" -> it.cameo; else -> it.group == filter && !it.minor
        }
    }.filter { p -> q.isBlank() || (listOf(p.name, p.about) + p.aliases).any { foldContains(it, q) } }.sortedByDescending { it.mentions }
    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = 16.dp), placeholder = { Text("Имя или прозвище") }, singleLine = true,
        leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(28.dp))
    LazyRow(contentPadding = PaddingValues(16.dp, 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(listOf("main" to "Главные", "all" to "Все", "new" to "Новые") + groups.map { it to it } + (if (people.any { it.minor && !it.cameo }) listOf("minor" to "Эпизодические") else emptyList()) + (if (people.any { it.cameo }) listOf("cameo" to "Упоминаются") else emptyList())) { (k, l) ->
            FilterChip(filter == k, { filter = k }, label = { Text(l) },
                leadingIcon = if (k in groups) ({ Box(Modifier.size(10.dp).clip(androidx.compose.foundation.shape.CircleShape).background(groupColor(k))) }) else null)
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (shown.isEmpty()) item { Text("Никого не нашлось", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(shown, key = { it.name }) { p ->
            OutlinedCard(Modifier.fillMaxWidth().animateItem().clip(CardDefaults.outlinedShape).combinedClickable(onClick = { onPick(p.name) }, onLongClick = { fix = p.name })) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Avatar(p.name, groupColor(p.group), 44)
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (p.group.isNotBlank()) Text(p.group, color = groupColor(p.group), style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (p.name == intel.narrator && intel.pov == "first") Text("рассказчик · «я»", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                        if (p.vol.isNotBlank()) Text("знаком по «${p.vol}»", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val alias = if (q.isNotBlank() && !foldContains(p.name, q)) p.aliases.firstOrNull { foldContains(it, q) } else null
                        alias?.let { Text("«$it» — это он(а)", style = MaterialTheme.typography.labelSmall) }
                        if (p.about.isNotBlank()) Text(p.about, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        if (p.note.isNotBlank()) Text("✎ " + p.note, style = MaterialTheme.typography.bodySmall)
                        val ties = tiesOf(intel, p.name, rels).take(6)
                        if (ties.isNotEmpty()) Text(ties.joinToString(" · ") { (o, w) -> o.substringBefore(' ') + " — " + w },
                            style = MaterialTheme.typography.labelMedium, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 4.dp))
                        ThinBar(p.mentions.toFloat() / maxM, groupColor(p.group), Modifier.padding(top = 8.dp))
                        Text("упоминаний: ${p.mentions}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                    }
                }
            }
        }
    }
    fix?.let { n -> PersonFixSheet(bookId, intel, n) { fix = null } }
}

private fun interpolate(a: Map<String, Triple<Float, Float, Int>>, b: Map<String, Triple<Float, Float, Int>>, f: Float): Map<String, Triple<Float, Float, Int>> =
    b.mapValues { (k, v) -> val s = a[k] ?: Triple(0f, 0f, v.third); Triple(s.first + (v.first - s.first) * f, s.second + (v.second - s.second) * f, v.third) }

private fun segDist(p: Offset, a: Offset, b: Offset): Float {
    val ab = b - a; val len = ab.x * ab.x + ab.y * ab.y
    if (len == 0f) return (p - a).getDistance()
    val t = (((p.x - a.x) * ab.x + (p.y - a.y) * ab.y) / len).coerceIn(0f, 1f)
    return (p - (a + ab * t)).getDistance()
}

private fun bfs(s: String, g: String, next: (String) -> List<String>): List<String>? {
    val prev = hashMapOf(s to "")
    val q = ArrayDeque(listOf(s))
    while (q.isNotEmpty()) { val x = q.removeFirst(); if (x == g) break; next(x).forEach { if (it !in prev) { prev[it] = x; q.addLast(it) } } }
    if (g !in prev) return null
    val out = ArrayList<String>(); var x = g
    while (x.isNotEmpty()) { out.add(0, x); x = prev[x] ?: "" }
    return out
}

/** Saves a picture into the phone's gallery ("Pictures/Material eReader"). */
internal suspend fun saveImage(ctx: android.content.Context, bmp: Bitmap, name: String) = withContext(Dispatchers.IO) {
    val v = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "$name-${System.currentTimeMillis()}.png"); put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Material eReader")
    }
    val uri = ctx.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v) ?: error("no uri")
    ctx.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("no stream")
}

/** Radius of the outer ring: leaves room for names under the nodes and for the buttons on the right. */
private fun mapRadius(w: Float, h: Float) = minOf(w - 120f, h - 90f).coerceAtLeast(100f) / 2f * .86f
