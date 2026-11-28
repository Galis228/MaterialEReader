package io.github.galis228.materialereader.ui.ai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.galis228.materialereader.ai.Ai
import io.github.galis228.materialereader.ai.AiTask
import io.github.galis228.materialereader.ai.IPlace
import io.github.galis228.materialereader.ai.ITheme
import io.github.galis228.materialereader.ai.Intel
import io.github.galis228.materialereader.data.Wishlist
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.*

// ============================ Places ============================

/** A schematic map of the book's places: big circles for places where much happens, a hero's route drawn through them. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PlacesScreen(bookId: String, focus: String?, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val bc = rememberBookCtx(bookId)
    var hero by rememberSaveable { mutableStateOf<String?>(null) }
    var open by remember { mutableStateOf(focus) }
    var fix by remember { mutableStateOf<String?>(null) }
    ToolScaffold("Карта мест", bc?.let { "«${it.entry.title}» · ${it.intel.places.size} мест" } ?: "", "tool-places", onBack) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.places.isEmpty()) { IntelEmpty(bookId, "Места появятся, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        val heroes = remember(intel) { intel.places.values.flatMap { it.people }.groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(8).map { it.key } }
        LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            item { FilterChip(hero == null, { hero = null }, label = { Text("Все места") }) }
            items(heroes) { h -> FilterChip(hero == h, { hero = if (hero == h) null else h }, label = { Text("Путь: ${h.substringBefore(' ')}") }, leadingIcon = { Avatar(h, groupColor(intel.people[h]?.group ?: ""), 18) }) }
        }
        val places = remember(intel) { intel.places.values.sortedBy { it.units.minOrNull() ?: 0 } }
        val route = remember(hero, places) { hero?.let { h -> places.filter { h in it.people }.sortedBy { p -> p.units.minOrNull() ?: 0 }.map { it.name } } }
        val maxU = places.maxOfOrNull { it.units.size }?.coerceAtLeast(1) ?: 1
        // the main places (where much happens) stand out; the rest are smaller and paler
        val mainCut = places.map { it.units.size }.sortedDescending().getOrElse(maxOf(0, places.size / 4)) { 1 }
        val measurer = rememberTextMeasurer()
        val ink = Color(0xFF3E2C10)
        val rowH = 118.dp
        val rows = (places.size + 1) / 2
        Text("Схема, а не география: места в порядке появления. Долгое нажатие — исправить.", Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp)).background(Color(0xFFF3EBDD)).verticalScroll(rememberScrollState())) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(rowH * rows + 40.dp)) {
                val w = constraints.maxWidth.toFloat()
                val dens = androidx.compose.ui.platform.LocalDensity.current.density
                // two columns, winding like a road: left-right, right-left
                fun at(i: Int): Offset { val row = i / 2; val col = if (row % 2 == 0) i % 2 else 1 - i % 2; return Offset(w * (if (col == 0) .27f else .73f), (rowH.value * row + 60f) * dens) }
                Canvas(Modifier.fillMaxSize().pointerInput(places) {
                    detectTapGestures(
                        onLongPress = { tap -> places.indices.minByOrNull { (at(it) - tap).getDistance() }?.takeIf { (at(it) - tap).getDistance() < 60.dp.toPx() }?.let { fix = places[it].name } },
                        onTap = { tap -> places.indices.minByOrNull { (at(it) - tap).getDistance() }?.takeIf { (at(it) - tap).getDistance() < 60.dp.toPx() }?.let { open = places[it].name } },
                    )
                }) {
                    val road = Path().apply { places.indices.forEach { i -> val o = at(i); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) } }
                    drawPath(road, Color(0xFFCDBFA6), style = Stroke(3.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f))))
                    route?.zipWithNext()?.forEach { (a, b) ->
                        val ia = places.indexOfFirst { it.name == a }; val ib = places.indexOfFirst { it.name == b }
                        if (ia >= 0 && ib >= 0) drawLine(groupColor(intel.people[hero]?.group ?: ""), at(ia), at(ib), 5.dp.toPx(), alpha = .85f)
                    }
                    places.forEachIndexed { i, p ->
                        val o = at(i)
                        val main = p.units.size >= mainCut
                        val on = route == null || p.name in route
                        val rad = ((if (main) 16f else 9f) + 12f * p.units.size / maxU).dp.toPx()
                        val col = if (main) Color(0xFF8D5A00) else Color(0xFFB8935A)
                        drawCircle(col.copy(alpha = if (on) .22f else .06f), rad + 6.dp.toPx(), o)
                        drawCircle(if (on) col else Color(0xFFD8CBB3), rad, o)
                        route?.indexOf(p.name)?.takeIf { it >= 0 }?.let { k ->
                            val tl = measurer.measure("${k + 1}", TextStyle(color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)); drawText(tl, topLeft = o - Offset(tl.size.width / 2f, tl.size.height / 2f))
                        }
                        // the name wraps within its half of the width, so neighbours never overlap
                        val tl = measurer.measure(IntelRulesCap(p.name), TextStyle(fontSize = if (main) 13.sp else 11.sp, fontFamily = FontFamily.Serif,
                            fontWeight = if (main) FontWeight.Bold else FontWeight.Normal, color = ink.copy(alpha = if (on) 1f else .4f), textAlign = TextAlign.Center),
                            maxLines = 2, overflow = TextOverflow.Ellipsis, constraints = androidx.compose.ui.unit.Constraints(maxWidth = (w * .44f).toInt()))
                        drawText(tl, topLeft = Offset((o.x - tl.size.width / 2f).coerceIn(4f, w - tl.size.width - 4f), o.y + rad + 4.dp.toPx()))
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        fix?.let { n -> PlaceFixSheet(bookId, intel, n) { fix = null } }
        open?.let { n -> intel.place(n)?.let { p -> PlaceSheet(intel, p, onOpenAt, onOpenTool) { open = null } } }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlaceSheet(intel: Intel, p: IPlace, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    CloseableSheet(onDismiss) {
        Text(IntelRulesCap(p.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (p.aliases.isNotEmpty()) Text("Ещё: " + p.aliases.take(4).joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(p.about, Modifier.padding(top = 6.dp))
        if (p.people.isNotEmpty()) {
            Text("Кто здесь бывает", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { p.people.forEach { n -> AssistChip(onClick = { onDismiss(); onOpenTool("map", n) }, label = { Text(n) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) } }
        }
        Text("Где в книге", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { p.units.sorted().take(16).forEach { u -> SuggestionChip(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, label = { Text(intel.units.getOrNull(u)?.title ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis) }) } }
        if (intel.entry(p.name) != null) TextButton(onClick = { onDismiss(); onOpenTool("ref", p.name) }) { Text("Статья в справочнике") }
    }
}

// ============================ Themes ============================

/** Themes and motifs: how loud each sounds part by part, with the moments where it's heard; two can be compared. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemesScreen(bookId: String, onBack: () -> Unit, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit) {
    val bc = rememberBookCtx(bookId)
    var motifs by rememberSaveable { mutableStateOf(false) }
    var compare by remember { mutableStateOf(listOf<String>()) }
    var open by remember { mutableStateOf<String?>(null) }
    ToolScaffold("Темы и мотивы", bc?.let { "«${it.entry.title}»" } ?: "", "tool-themes", onBack) {
        if (bc == null) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return@ToolScaffold }
        val intel = bc.intel
        if (intel.themes.isEmpty()) { IntelEmpty(bookId, "Темы проявятся, когда ИИ прочитает книгу до твоего места."); return@ToolScaffold }
        IntelProgressBar(bookId)
        val last = intel.units.indexOfLast { it.doneTo > it.start }.coerceAtLeast(0)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(16.dp, 6.dp)) {
            SegmentedButton(!motifs, { motifs = false }, SegmentedButtonDefaults.itemShape(0, 2)) { Text("Темы") }
            SegmentedButton(motifs, { motifs = true }, SegmentedButtonDefaults.itemShape(1, 2)) { Text("Образы-мотивы") }
        }
        val colors = listOf(Color(0xFF6750A4), Color(0xFFE8710A))
        if (compare.size == 2) Surface(Modifier.fillMaxWidth().padding(16.dp, 4.dp), shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(12.dp)) {
                Row { compare.forEachIndexed { i, n -> Text("● $n  ", color = colors[i], fontWeight = FontWeight.SemiBold) }; Spacer(Modifier.weight(1f)); Icon(Icons.Rounded.Close, "Сбросить", Modifier.clickableNoRipple { compare = emptyList() }) }
                Canvas(Modifier.fillMaxWidth().height(90.dp)) {
                    compare.forEachIndexed { ci, n ->
                        val t = intel.themes[n] ?: return@forEachIndexed
                        val path = Path()
                        (0..last).forEach { u -> val x = if (last == 0) 0f else size.width * u / last; val y = size.height * (1 - (t.weight[u] ?: 0) / 3f); if (u == 0) path.moveTo(x, y) else path.lineTo(x, y) }
                        drawPath(path, colors[ci], style = Stroke(3.dp.toPx()))
                    }
                }
                val both = (0..last).filter { (intel.themes[compare[0]]?.weight?.get(it) ?: 0) >= 2 && (intel.themes[compare[1]]?.weight?.get(it) ?: 0) >= 2 }
                Text(if (both.isEmpty()) "Сильно вместе не звучат." else "Сильнее всего вместе: " + both.take(3).joinToString { intel.units[it].title.take(20) }, style = MaterialTheme.typography.bodySmall)
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val shownThemes = intel.themes.values.filter { it.motif == motifs }.sortedByDescending { it.weight.values.sum() }
            if (shownThemes.isEmpty()) item {
                Text(if (motifs) "Повторяющихся образов (предметов, символов) пока не найдено." else "Тем пока не найдено — они появятся по мере чтения.",
                    Modifier.padding(8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(shownThemes, key = { it.name }) { t ->
                val sel = compare.indexOf(t.name)
                OutlinedCard(onClick = { open = t.name }, Modifier.fillMaxWidth().animateItem(), border = BorderStroke(if (sel >= 0) 2.dp else 1.dp, if (sel >= 0) colors[sel] else MaterialTheme.colorScheme.outlineVariant)) {
                    Column(Modifier.padding(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(IntelRulesCap(t.name), fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { compare = if (sel >= 0) compare - t.name else (compare + t.name).takeLast(2) }) { Text(if (sel >= 0) "Убрать" else "Сравнить") }
                        }
                        Text(t.desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ThemeBars(t, last, if (sel >= 0) colors[sel] else MaterialTheme.colorScheme.primary)
                        Row(Modifier.fillMaxWidth()) {
                            Text(intel.units.firstOrNull()?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text(intel.units.getOrNull(last)?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        open?.let { n -> intel.themes[n]?.let { t -> ThemeSheet(intel, t, onOpenAt, onOpenTool) { open = null } } }
    }
}

@Composable
private fun ThemeBars(t: ITheme, last: Int, color: Color) {
    Canvas(Modifier.fillMaxWidth().height(28.dp).padding(top = 6.dp)) {
        val n = last + 1
        val w = size.width / n
        (0 until n).forEach { u ->
            val v = t.weight[u] ?: 0
            if (v > 0) drawRect(color.copy(alpha = .35f + .2f * v), Offset(u * w + w * .15f, size.height * (1 - v / 3f)), androidx.compose.ui.geometry.Size(w * .7f, size.height * v / 3f))
            else drawRect(color.copy(alpha = .08f), Offset(u * w + w * .15f, size.height - 2.dp.toPx()), androidx.compose.ui.geometry.Size(w * .7f, 2.dp.toPx()))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSheet(intel: Intel, t: ITheme, onOpenAt: (Int) -> Unit, onOpenTool: (String, String?) -> Unit, onDismiss: () -> Unit) {
    CloseableSheet(onDismiss) {
        Text(IntelRulesCap(t.name), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(if (t.motif) "Образ-мотив" else "Тема", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        Text(t.desc, Modifier.padding(top = 6.dp))
        Text("Где звучит", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.labelLarge)
        Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            t.moments.sortedBy { it.first }.forEach { (u, m) ->
                Surface(onClick = { intel.units.getOrNull(u)?.let { onOpenAt(it.start) } }, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(intel.units.getOrNull(u)?.title ?: "", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(IntelRulesCap(m), style = MaterialTheme.typography.bodyMedium)
                        }
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, "К месту в книге", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (t.people.isNotEmpty()) FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            t.people.filter { intel.people[it]?.minor != true }.forEach { n -> AssistChip(onClick = { onDismiss(); onOpenTool("map", n) }, label = { Text(n) }, leadingIcon = { Avatar(n, groupColor(intel.people[n]?.group ?: ""), 20) }) }
        }
    }
}

// ============================ AI-made pages, cached per book ============================

/** A JSON answer the AI made once for a book (poster, similar books); remade on demand. */
@Composable
private fun rememberAiJson(bookId: String, kind: String, task: AiTask, prompt: (Intel) -> Pair<String, String>?, intel: Intel?): AiJsonState {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val file = remember(bookId, kind) { File(File(ctx.filesDir, "intel").apply { mkdirs() }, "$bookId.$kind.json") }
    val st = remember(bookId, kind) { AiJsonState() }
    LaunchedEffect(file) { st.json = withContext(Dispatchers.IO) { runCatching { JSONObject(file.readText()) }.getOrNull() } ; st.loaded = true }
    st.make = make@{
        val i = intel ?: return@make
        val (sys, user) = prompt(i) ?: run { st.error = "Пока мало прочитано"; return@make }
        st.busy = true; st.error = null
        scope.launch {
            try {
                val raw = Ai.get(ctx).completeFor(task, sys, user, maxOut = 1200)
                val o = raw.substring(raw.indexOf('{').coerceAtLeast(0), (raw.lastIndexOf('}') + 1).coerceAtLeast(0)).let { JSONObject(it) }
                withContext(Dispatchers.IO) { File(file.path + ".tmp").apply { writeText(o.toString()); renameTo(file) } }
                st.json = o
            } catch (e: CancellationException) { throw e } catch (e: Exception) { st.error = "Не получилось: ${e.message ?: "ответ не разобран"}" }
            st.busy = false
        }
    }
    return st
}

private class AiJsonState {
    var json by mutableStateOf<JSONObject?>(null)
    var loaded by mutableStateOf(false)
    var busy by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var make: () -> Unit = {}
}

private fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }

// ============================ Plot poster ============================

@Composable
fun PlotScreen(bookId: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bc = rememberBookCtx(bookId)
    val st = rememberAiJson(bookId, "plot", AiTask.PLOT, { i ->
        val lines = i.recaps.values.sortedBy { it.unit }.joinToString("\n") { "${i.units.getOrNull(it.unit)?.title}: ${it.line}" }
        if (lines.isBlank()) null else
            "Ты делаешь постер сюжета книги по краткому пересказу прочитанного. Без спойлеров дальше прочитанного. Отвечай одним JSON без markdown." to
                "Книга: «${bc?.entry?.title}», ${bc?.entry?.author}.\nПересказ по частям:\n$lines\n\n" +
                "JSON: {\"logline\":\"суть в одном предложении\",\"acts\":[{\"t\":\"название акта, 1–3 слова\",\"d\":\"что в нём, одна фраза\"}] (3–5 актов),\"stakes\":\"что на кону\",\"question\":\"главный открытый вопрос\",\"mood\":\"настроение книги, 2–3 слова\"}"
    }, bc?.intel)
    val layer = rememberGraphicsLayer()
    ToolScaffold("Сюжет одним экраном", bc?.entry?.title ?: "", "tool-plot", onBack, actions = {
        IconButton(onClick = st.make, enabled = !st.busy) { Icon(Icons.Rounded.Refresh, "Обновить") }
        IconButton(enabled = st.json != null, onClick = { scope.launch { val ok = runCatching { saveImage(ctx, layer.toImageBitmap().asAndroidBitmap(), "syuzhet") }.isSuccess; toast(ctx, if (ok) "Постер сохранён в «Изображения»" else "Не удалось сохранить") } }) { Icon(Icons.Rounded.Download, "Сохранить картинкой") }
    }) {
        if (bc == null || !st.loaded) { Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }; return@ToolScaffold }
        if (bc.intel.recaps.isEmpty()) { IntelEmpty(bookId, "Постер соберётся из пересказов — сначала ИИ должен прочитать книгу до твоего места."); return@ToolScaffold }
        val o = st.json
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            st.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (o == null) {
                Text("Вся прочитанная история на одном листе: суть, акты, что на кону.", textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(12.dp))
                if (st.busy) CircularProgressIndicator() else Button(onClick = st.make) { Text("Собрать постер") }
                return@Column
            }
            val people = bc.intel.people.values.sortedByDescending { it.mentions }.take(5)
            Column(Modifier.fillMaxWidth().drawWithContent { layer.record { this@drawWithContent.drawContent() }; drawLayer(layer) }
                .clip(RoundedCornerShape(28.dp)).background(Brush.verticalGradient(listOf(Color(0xFF1D1B33), Color(0xFF3B2F5E), Color(0xFF6B3F5E)))).padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text(o.optString("mood").uppercase(), color = Color(0xFFFFD8A8), style = MaterialTheme.typography.labelMedium, letterSpacing = 3.sp)
                Text(bc.entry.title, color = Color.White, fontFamily = FontFamily.Serif, fontSize = 30.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 34.sp, modifier = Modifier.padding(top = 6.dp))
                Text(bc.entry.author, color = Color.White.copy(alpha = .7f), style = MaterialTheme.typography.bodyMedium)
                Text(o.optString("logline"), color = Color.White, fontFamily = FontFamily.Serif, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy((-8).dp)) { people.forEach { Avatar(it.name, groupColor(it.group), 40) } }
                Text(people.joinToString(" · ") { it.name.substringBefore(' ') }, color = Color.White.copy(alpha = .75f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                Spacer(Modifier.height(16.dp))
                o.optJSONArray("acts").objs().forEachIndexed { i, a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                        Text("${i + 1}", color = Color(0xFFFFD8A8), fontSize = 24.sp, fontFamily = FontFamily.Serif, modifier = Modifier.width(30.dp))
                        Column { Text(a.optString("t"), color = Color.White, fontWeight = FontWeight.Bold); Text(a.optString("d"), color = Color.White.copy(alpha = .8f), style = MaterialTheme.typography.bodySmall) }
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 12.dp), color = Color.White.copy(alpha = .2f))
                Text("НА КОНУ", color = Color(0xFFFFD8A8), style = MaterialTheme.typography.labelSmall, letterSpacing = 2.sp)
                Text(o.optString("stakes"), color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
                Text("?  " + o.optString("question"), color = Color.White, fontFamily = FontFamily.Serif, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 12.dp))
                Text("прочитано до: ${bc.intel.units.lastOrNull { it.doneTo > it.start }?.title ?: ""}", color = Color.White.copy(alpha = .5f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 14.dp))
            }
        }
    }
}

// ============================ Similar books ============================

@Composable
fun SimilarScreen(bookId: String, onBack: () -> Unit, onFind: (String) -> Unit) {
    val ctx = LocalContext.current
    val bc = rememberBookCtx(bookId)
    val wishes by remember { Wishlist.get(ctx) }.all.collectAsState()
    var mood by rememberSaveable { mutableStateOf("like") }
    val st = rememberAiJson(bookId, "similar-$mood", AiTask.SIMILAR, { i ->
        val themes = i.themes.values.sortedByDescending { it.weight.values.sum() }.take(6).joinToString { it.name }
        val ask = when (mood) { "lighter" -> "похожие, но легче и короче"; "deeper" -> "похожие, но глубже и сложнее"; "classic" -> "классика, вышедшая из общественного достояния"; else -> "самые похожие по настроению и темам" }
        "Ты подбираешь книги читателю. Только реально существующие книги. Отвечай одним JSON без markdown." to
            "Сейчас читаю: «${bc?.entry?.title}», ${bc?.entry?.author}. Темы: $themes.\nНужно: $ask.\n" +
            "JSON: {\"books\":[{\"t\":\"название\",\"a\":\"автор\",\"why\":\"чем похожа, одна фраза\"}]} — 6 книг, не этого автора."
    }, bc?.intel)
    LaunchedEffect(st.loaded, mood) { if (st.loaded && st.json == null && !st.busy && bc != null) st.make() }
    ToolScaffold("Похожие книги", bc?.entry?.title ?: "", "tool-similar", onBack, actions = {
        IconButton(onClick = st.make, enabled = !st.busy) { Icon(Icons.Rounded.Refresh, "Другие") }
    }) {
        LazyRow(contentPadding = PaddingValues(16.dp, 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(listOf("like" to "Похожие", "lighter" to "Полегче", "deeper" to "Поглубже", "classic" to "Классика бесплатно")) { (k, l) -> FilterChip(mood == k, { mood = k }, label = { Text(l) }) }
        }
        st.error?.let { Text(it, Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
        if (st.busy && st.json == null) Box(Modifier.fillMaxWidth().padding(32.dp), Alignment.Center) { CircularProgressIndicator() }
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(st.json?.optJSONArray("books").objs(), key = { it.optString("t") + it.optString("a") }) { b ->
                val t = b.optString("t"); val a = b.optString("a")
                val wished = wishes.any { it.id == "ai:" + (t + "|" + a).lowercase() }
                OutlinedCard(Modifier.fillMaxWidth().animateItem()) {
                    Column(Modifier.padding(14.dp)) {
                        Text(t, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(a, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(b.optString("why"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { onFind("$t $a".trim()) }) { Icon(Icons.Rounded.Search, null, Modifier.size(18.dp)); Text(" В каталогах") }
                            OutlinedButton(onClick = { val w = Wishlist.get(ctx); if (wished) w.remove("ai:" + (t + "|" + a).lowercase()) else w.addByName(t, a, b.optString("why")) }) {
                                Icon(if (wished) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder, null, Modifier.size(18.dp)); Text(if (wished) " В списке" else " Хочу прочитать")
                            }
                        }
                    }
                }
            }
            item { Text("Ищем только в легальных бесплатных каталогах: Викитека, Gutenberg и твои OPDS.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

internal fun IntelRulesCap(s: String) = io.github.galis228.materialereader.ai.IntelRules.cap(s)
