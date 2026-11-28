package io.github.galis228.materialereader.ai

import android.content.Context
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.parse.ParsedBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/*
 * Everything the AI knows about a book, built chapter by chapter as you read (never past your place):
 * characters and their ties, events, places, the reference book, themes and a recap of every part.
 * One request per part covers all of it for each model in use, so the text is read once per model.
 */

class IPerson(val name: String, var group: String, var about: String, val aliases: MutableSet<String>, var first: Int,
              var mentions: Int, val units: MutableSet<Int>, var scene: String, var note: String = "",
              /** "m", "f" or "" — for «отец / мать», «брат / сестра». */
              var sex: String = "",
              /** An episodic, nameless or one-off figure: kept, but folded away. */
              var minor: Boolean = false)
/**
 * A tie: [b] is [kind] of [a] («Джованни» is "parent" of «Эцио»). The app words it from either side, so no direction mix-ups.
 * [label] is only used for "other" (and old data). [type] is the line style family derived from [kind].
 */
class IRel(var a: String, var b: String, var label: String, var type: String, val from: Int, var until: Int? = null, var mine: Boolean = false, var kind: String = "")
class IEvent(val id: Long, var unit: Int, var title: String, var text: String, var type: String, var imp: Int, val people: List<String>,
             var date: String, var year: Double?, var mine: Boolean = false, var pinned: Boolean = false, var gone: Boolean = false)
class IPlace(val name: String, var about: String, val units: MutableSet<Int>, val people: MutableSet<String>, val aliases: MutableSet<String> = HashSet())
class IEntry(val name: String, var section: String, val aliases: MutableSet<String>, var def: String, var first: Int, var mentions: Int,
             val related: MutableSet<String>, val people: MutableSet<String>, val snippets: MutableList<Pair<Int, String>>, var mine: Boolean = false)
class ITheme(val name: String, var motif: Boolean, var desc: String, val weight: MutableMap<Int, Int>, val moments: MutableList<Pair<Int, String>>, val people: MutableSet<String>)
class IQuiz(val q: String, val options: List<String>, val right: Int)
class IRecap(val unit: Int, var line: String, var kid: String, var details: String, val who: List<String>, val changes: List<String>,
             var open: String, var moment: String, var quote: String, var quiz: IQuiz?, var updatedAt: Long = System.currentTimeMillis())
/** A stretch of the book read in one request: one or more chapters. [doneTo] is how far it has been read (exclusive block). */
class IUnit(val index: Int, var title: String, val start: Int, val end: Int, var doneTo: Int = start, var renamed: Boolean = false)

class Intel(val bookId: String) {
    val units = ArrayList<IUnit>()
    val people = LinkedHashMap<String, IPerson>()
    val rels = ArrayList<IRel>()
    val events = ArrayList<IEvent>()
    val places = LinkedHashMap<String, IPlace>()
    val entries = LinkedHashMap<String, IEntry>()
    val themes = LinkedHashMap<String, ITheme>()
    val recaps = HashMap<Int, IRecap>()
    /** Families and sides of the book («Аудиторе», «Пацци», «шайка Вьери»): people's groups are picked from these. */
    val families = ArrayList<String>()
    /** The reader's corrections, which the AI follows from then on: alias → the right name; names that aren't people / places. */
    val samePeople = HashMap<String, String>()
    val notPeople = HashSet<String>()
    val samePlaces = HashMap<String, String>()
    val notPlaces = HashSet<String>()
    /** Dollars spent on this book in the cloud, and the model that read it last. */
    var spent = 0.0
    var model = ""
    var updatedAt = 0L
    /** Read up to (exclusive block) — nothing here comes from further on. */
    val readTo get() = units.filter { it.doneTo > it.start }.maxOfOrNull { it.doneTo } ?: 0
    fun unitOf(block: Int) = units.lastOrNull { it.start <= block } ?: units.firstOrNull()
    val isEmpty get() = people.isEmpty() && events.isEmpty() && recaps.isEmpty()

    /** Finds a character by name, alias or a word of the name ("Пьер", "граф Безухов"). */
    fun person(q: String): IPerson? {
        val k = q.trim().lowercase()
        if (k.isEmpty()) return null
        samePeople.entries.firstOrNull { it.key.lowercase() == k }?.let { people[it.value]?.let { p -> return p } }
        people.values.firstOrNull { it.name.lowercase() == k || it.aliases.any { a -> a.lowercase() == k } }?.let { return it }
        val stem = k.take(maxOf(3, k.length - 2))
        return people.values.filter { p -> (listOf(p.name) + p.aliases).any { n -> n.lowercase().split(' ').any { w -> w.startsWith(stem) } } }
            .maxByOrNull { it.mentions }
    }
    fun entry(q: String): IEntry? {
        val k = q.trim().lowercase(); if (k.isEmpty()) return null
        val stem = k.take(maxOf(3, k.length - 2))
        return entries.values.firstOrNull { e -> (listOf(e.name) + e.aliases).any { it.lowercase() == k } }
            ?: entries.values.firstOrNull { e -> (listOf(e.name) + e.aliases).any { it.lowercase().startsWith(stem) } }
    }
    fun place(q: String): IPlace? {
        val k = q.trim().lowercase(); if (k.isEmpty()) return null
        val stem = k.take(maxOf(3, k.length - 2))
        samePlaces.entries.firstOrNull { it.key.lowercase() == k }?.let { places[it.value]?.let { p -> return p } }
        return places.values.firstOrNull { it.name.lowercase() == k || it.aliases.any { a -> a.lowercase() == k } }
            ?: places.values.firstOrNull { it.name.lowercase().startsWith(stem) }
    }
    fun visibleEvents() = events.filter { !it.gone }
    fun relsAt(unit: Int) = rels.filter { it.from <= unit && (it.until == null || unit < it.until!!) && people[it.a]?.let { p -> p.first <= unit } == true && people[it.b]?.let { p -> p.first <= unit } == true }

    // ---- JSON ----
    fun toJson(): JSONObject = JSONObject().apply {
        put("v", 2); put("updated", updatedAt); put("spent", spent); put("model", model)
        put("fam", JSONArray(families))
        put("sameP", JSONObject(samePeople as Map<*, *>)); put("notP", JSONArray(notPeople.toList()))
        put("sameL", JSONObject(samePlaces as Map<*, *>)); put("notL", JSONArray(notPlaces.toList()))
        put("units", JSONArray(units.map { JSONObject().put("i", it.index).put("t", it.title).put("s", it.start).put("e", it.end).put("d", it.doneTo).put("rn", it.renamed) }))
        put("people", JSONArray(people.values.map { p -> JSONObject().put("n", p.name).put("g", p.group).put("a", p.about).put("al", JSONArray(p.aliases.toList()))
            .put("f", p.first).put("m", p.mentions).put("u", JSONArray(p.units.toList())).put("sc", p.scene).put("note", p.note).put("sx", p.sex).put("mn", p.minor) }))
        put("rels", JSONArray(rels.map { r -> JSONObject().put("a", r.a).put("b", r.b).put("l", r.label).put("t", r.type).put("f", r.from).put("un", r.until ?: -1).put("mine", r.mine).put("k", r.kind) }))
        put("events", JSONArray(events.map { e -> JSONObject().put("id", e.id).put("u", e.unit).put("t", e.title).put("d", e.text).put("k", e.type).put("i", e.imp)
            .put("p", JSONArray(e.people)).put("date", e.date).put("y", e.year ?: JSONObject.NULL).put("mine", e.mine).put("pin", e.pinned).put("gone", e.gone) }))
        put("places", JSONArray(places.values.map { p -> JSONObject().put("n", p.name).put("a", p.about).put("u", JSONArray(p.units.toList())).put("p", JSONArray(p.people.toList())).put("al", JSONArray(p.aliases.toList())) }))
        put("entries", JSONArray(entries.values.map { e -> JSONObject().put("n", e.name).put("s", e.section).put("al", JSONArray(e.aliases.toList())).put("d", e.def)
            .put("f", e.first).put("m", e.mentions).put("r", JSONArray(e.related.toList())).put("p", JSONArray(e.people.toList()))
            .put("sn", JSONArray(e.snippets.map { JSONArray().put(it.first).put(it.second) })).put("mine", e.mine) }))
        put("themes", JSONArray(themes.values.map { t -> JSONObject().put("n", t.name).put("mo", t.motif).put("d", t.desc)
            .put("w", JSONObject(t.weight.mapKeys { it.key.toString() })).put("x", JSONArray(t.moments.map { JSONArray().put(it.first).put(it.second) })).put("p", JSONArray(t.people.toList())) }))
        put("recaps", JSONArray(recaps.values.map { r -> JSONObject().put("u", r.unit).put("l", r.line).put("k", r.kid).put("d", r.details).put("w", JSONArray(r.who))
            .put("c", JSONArray(r.changes)).put("o", r.open).put("m", r.moment).put("q", r.quote).put("at", r.updatedAt)
            .put("z", r.quiz?.let { z -> JSONObject().put("q", z.q).put("o", JSONArray(z.options)).put("r", z.right) } ?: JSONObject.NULL) }))
    }

    companion object {
        private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        private fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { optInt(it) }
        private fun JSONArray?.pairs(): MutableList<Pair<Int, String>> = if (this == null) ArrayList() else (0 until length()).mapNotNull { optJSONArray(it)?.let { a -> a.optInt(0) to a.optString(1) } }.toMutableList()
        fun fromJson(id: String, o: JSONObject): Intel = Intel(id).apply {
            updatedAt = o.optLong("updated"); spent = o.optDouble("spent", 0.0).takeIf { !it.isNaN() } ?: 0.0; model = o.optString("model")
            families += o.optJSONArray("fam").strings()
            o.optJSONObject("sameP")?.let { m -> m.keys().forEach { k -> samePeople[k] = m.optString(k) } }
            notPeople += o.optJSONArray("notP").strings()
            o.optJSONObject("sameL")?.let { m -> m.keys().forEach { k -> samePlaces[k] = m.optString(k) } }
            notPlaces += o.optJSONArray("notL").strings()
            o.optJSONArray("units")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { u -> units += IUnit(u.getInt("i"), u.optString("t"), u.getInt("s"), u.getInt("e"), u.optInt("d", u.getInt("s")), u.optBoolean("rn")) } }
            o.optJSONArray("people")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { p ->
                people[p.getString("n")] = IPerson(p.getString("n"), p.optString("g"), p.optString("a"), p.optJSONArray("al").strings().toMutableSet(), p.optInt("f"), p.optInt("m"),
                    p.optJSONArray("u").ints().toMutableSet(), p.optString("sc"), p.optString("note"), p.optString("sx"), p.optBoolean("mn")) } }
            o.optJSONArray("rels")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { r ->
                rels += IRel(r.getString("a"), r.getString("b"), r.optString("l"), r.optString("t", "other"), r.optInt("f"), r.optInt("un", -1).takeIf { it >= 0 }, r.optBoolean("mine"), r.optString("k")) } }
            o.optJSONArray("events")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { e ->
                events += IEvent(e.getLong("id"), e.optInt("u"), e.optString("t"), e.optString("d"), e.optString("k", "turn"), e.optInt("i", 2), e.optJSONArray("p").strings(),
                    e.optString("date"), if (e.isNull("y")) null else e.optDouble("y"), e.optBoolean("mine"), e.optBoolean("pin"), e.optBoolean("gone")) } }
            o.optJSONArray("places")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { p ->
                places[p.getString("n")] = IPlace(p.getString("n"), p.optString("a"), p.optJSONArray("u").ints().toMutableSet(), p.optJSONArray("p").strings().toMutableSet(), p.optJSONArray("al").strings().toMutableSet()) } }
            o.optJSONArray("entries")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { e ->
                entries[e.getString("n")] = IEntry(e.getString("n"), e.optString("s", "idea"), e.optJSONArray("al").strings().toMutableSet(), e.optString("d"), e.optInt("f"), e.optInt("m"),
                    e.optJSONArray("r").strings().toMutableSet(), e.optJSONArray("p").strings().toMutableSet(), e.optJSONArray("sn").pairs(), e.optBoolean("mine")) } }
            o.optJSONArray("themes")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { t ->
                val w = HashMap<Int, Int>(); t.optJSONObject("w")?.let { wo -> wo.keys().forEach { k -> w[k.toInt()] = wo.optInt(k) } }
                themes[t.getString("n")] = ITheme(t.getString("n"), t.optBoolean("mo"), t.optString("d"), w, t.optJSONArray("x").pairs(), t.optJSONArray("p").strings().toMutableSet()) } }
            o.optJSONArray("recaps")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { r ->
                val z = r.optJSONObject("z")?.let { IQuiz(it.optString("q"), it.optJSONArray("o").strings(), it.optInt("r")) }
                recaps[r.getInt("u")] = IRecap(r.getInt("u"), r.optString("l"), r.optString("k"), r.optString("d"), r.optJSONArray("w").strings(), r.optJSONArray("c").strings(),
                    r.optString("o"), r.optString("m"), r.optString("q"), z, r.optLong("at")) } }
        }
    }
}

/** Which parts of [Intel] a task fills. */
enum class IntelPart(val task: AiTask) { PEOPLE(AiTask.MAP), EVENTS(AiTask.TIME), PLACES(AiTask.PLACES), ENTRIES(AiTask.REF), THEMES(AiTask.THEMES), RECAP(AiTask.RECAP) }

data class IntelProgress(val running: Boolean, val done: Int, val total: Int, val error: String? = null, val paused: String? = null)

/** Builds and keeps [Intel] for books. */
class IntelRepo private constructor(private val ctx: Context) {
    private val dir = File(ctx.filesDir, "intel").apply { mkdirs() }
    /** Loaded books, the most recently used last; only a few are kept in memory. */
    private val cache = java.util.Collections.synchronizedMap(LinkedHashMap<String, Intel>(8, .75f, true))
    private val fileLock = Mutex()
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = HashMap<String, Job>()
    private val _progress = MutableStateFlow<Map<String, IntelProgress>>(emptyMap())
    val progress: StateFlow<Map<String, IntelProgress>> = _progress.asStateFlow()
    /** Bumped whenever some book's intel changes, so screens can reload. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun file(id: String) = File(dir, "$id.json")

    /** Books the AI has started reading (cheap: just the file names). */
    fun knownBooks(): Set<String> = dir.list()?.filter { it.endsWith(".json") && it.indexOf('.') == it.length - 5 }?.map { it.dropLast(5) }?.toSet() ?: emptySet()

    suspend fun get(id: String): Intel = lock.withLock {
        cache[id] ?: withContext(Dispatchers.IO) {
            runCatching { Intel.fromJson(id, JSONObject(file(id).readText())) }.getOrElse { Intel(id) }
                .also { val (t, a) = meta(id); runCatching { IntelTidy.tidy(it, t, a) } }
        }.also {
            cache[id] = it
            // keep memory small: drop the least recently used books that aren't being read right now
            synchronized(cache) {
                val extra = cache.size - 4
                if (extra > 0) cache.keys.filter { k -> k != id && jobs[k]?.isActive != true }.take(extra).forEach { k -> cache.remove(k) }
            }
        }
    }

    /**
     * A private copy for screens: the background reader keeps changing the live one, and walking
     * a map while it changes would crash. With [series] earlier volumes are included.
     */
    suspend fun snapshot(id: String, series: Boolean = true): Intel = withContext(Dispatchers.Default) {
        suspend fun copy(x: String): Intel { val live = get(x); val json = lock.withLock { live.toJson().toString() }; return Intel.fromJson(x, JSONObject(json)) }
        val me = copy(id)
        if (!series || !seriesMemory) return@withContext me
        combine(me, previousVolumes(id).map { copy(it) })
    }

    /** Applies a user's change (a note, a fixed relation, an own event…) to the live intel and saves it. */
    suspend fun edit(id: String, change: (Intel) -> Unit) { val i = get(id); lock.withLock { change(i) }; save(i) }

    suspend fun save(i: Intel) = withContext(Dispatchers.IO) {
        // a stale copy (the book was re-read or forgotten meanwhile) must not overwrite the current one
        cache[i.bookId]?.let { if (it !== i) return@withContext }
        i.updatedAt = System.currentTimeMillis()
        val text = lock.withLock { i.toJson().toString() }
        fileLock.withLock {
            val tmp = File(dir, "${i.bookId}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file(i.bookId))) { file(i.bookId).delete(); tmp.renameTo(file(i.bookId)) }
        }
        _version.value++
    }

    fun forget(id: String) {
        jobs.remove(id)?.cancel(); cache[id] = Intel(id) // an empty one, so a stopping job cannot write the old data back
        dir.listFiles()?.filter { it.name.startsWith("$id.") }?.forEach { it.delete() }
        _progress.value = _progress.value - id
        _version.value++
    }

    /**
     * The same intel with what earlier volumes of the series knew, when "remember past volumes" is on.
     * Earlier volumes' people, places, entries and themes come first; their parts get index -1.
     */
    /** Earlier volumes of the same series, oldest first. */
    fun previousVolumes(id: String): List<String> {
        val lib = Library.get(ctx)
        val e = lib.entry(id) ?: return emptyList()
        if (e.series.isBlank()) return emptyList()
        return lib.books.value.filter { it.series.equals(e.series, true) && it.seriesIndex < e.seriesIndex && it.id != id }.sortedBy { it.seriesIndex }.map { it.id }
    }

    private fun combine(me: Intel, prev: List<Intel>): Intel {
        if (prev.isEmpty()) return me
        val id = me.bookId
        val out = Intel(id)
        out.units += me.units
        prev.forEach { o ->
            o.people.values.forEach { p -> out.people.getOrPut(p.name) { IPerson(p.name, p.group, p.about, p.aliases.toMutableSet(), -1, p.mentions, mutableSetOf(-1), p.scene, p.note) } }
            o.rels.forEach { r -> out.rels += IRel(r.a, r.b, r.label, r.type, -1, null, r.mine) }
            o.places.values.forEach { p -> out.places.getOrPut(p.name) { IPlace(p.name, p.about, mutableSetOf(-1), p.people.toMutableSet()) } }
            o.entries.values.forEach { en -> out.entries.getOrPut(en.name) { IEntry(en.name, en.section, en.aliases.toMutableSet(), en.def, -1, en.mentions, en.related.toMutableSet(), en.people.toMutableSet(), ArrayList(), en.mine) } }
        }
        me.people.values.forEach { p -> val q = out.people[p.name]; if (q == null) out.people[p.name] = p else { q.units += p.units; q.mentions += p.mentions; if (q.about.isBlank()) q.about = p.about } }
        out.rels += me.rels; out.events += me.events
        me.places.values.forEach { p -> out.places[p.name]?.let { q -> q.units += p.units; q.people += p.people } ?: run { out.places[p.name] = p } }
        me.entries.values.forEach { en -> out.entries[en.name]?.let { q -> q.mentions += en.mentions; q.snippets += en.snippets } ?: run { out.entries[en.name] = en } }
        out.themes.putAll(me.themes); out.recaps.putAll(me.recaps)
        return out
    }

    var seriesMemory: Boolean
        get() = ctx.getSharedPreferences("ai_tasks", 0).getBoolean("series_memory", true)
        set(v) { ctx.getSharedPreferences("ai_tasks", 0).edit().putBoolean("series_memory", v).apply(); _version.value++ }

    /**
     * Splits the book into parts of about [target] characters along chapter starts, skipping the cover,
     * title page and contents, with readable titles («Глава 3», «Главы 3–5»).
     */
    private fun plan(book: ParsedBook, target: Int, bookTitle: String, author: String): List<IUnit> {
        val starts = (listOf(0) + book.chapters.map { it.startBlock }).filter { it in book.blocks.indices }.distinct().sorted()
        val bounds = starts.drop(1) + book.blocks.size
        val raw = book.chapters.associate { it.startBlock to it.title }
        data class Ch(val start: Int, val end: Int, val title: String, val chars: Int)
        var chs = starts.zip(bounds).map { (s0, e0) -> Ch(s0, e0, raw[s0].orEmpty(), (s0 until e0).sumOf { book.blocks[it].text.length }) }
        // front matter only at the very beginning, and never the whole book
        val skip = chs.takeWhile { it.chars < 200 || IntelRules.isFrontMatter(it.title, it.chars, bookTitle, author) }.size
        if (skip < chs.size) chs = chs.drop(skip)
        var n = 0
        val named = chs.map { c -> if (c.chars >= 200) n++; c.copy(title = IntelRules.chapterTitle(c.title, maxOf(1, n), bookTitle, author)) }
        val out = ArrayList<IUnit>()
        var group = ArrayList<Ch>()
        fun flush() {
            if (group.isEmpty()) return
            out += IUnit(0, IntelRules.unitTitle(group.first().title, group.last().title, group.size), group.first().start, group.last().end)
            group = ArrayList()
        }
        for (c in named) {
            group += c
            if (group.sumOf { it.chars } >= target) flush()
        }
        flush()
        // a giant chapter is cut into pieces too: «Глава 4 (1/3)»
        return out.flatMap { u ->
            val len = (u.start until u.end).sumOf { book.blocks[it].text.length }
            if (len <= target * 2) listOf(u) else {
                val pieces = ArrayList<Pair<Int, Int>>(); var st = u.start; var acc = 0
                for (bl in u.start until u.end) { acc += book.blocks[bl].text.length; if (acc >= target || bl == u.end - 1) { pieces += st to bl + 1; st = bl + 1; acc = 0 } }
                pieces.mapIndexed { k, (s0, e0) -> IUnit(0, "${u.title} (${k + 1}/${pieces.size})", s0, e0) }
            }
        }.mapIndexed { i, u -> IUnit(i, u.title, u.start, u.end, u.start) }
    }

    private fun meta(id: String): Pair<String, String> = Library.get(ctx).entry(id)?.let { it.title to it.author } ?: ("" to "")

    /** The model chosen for one book («Перечитать начисто лучшей моделью»), or null for the per-task choice. */
    fun bookModel(id: String): ModelRef? = ctx.getSharedPreferences("ai_tasks", 0).getString("book_$id", null)?.let { ModelRef(it) }
    fun setBookModel(id: String, m: ModelRef?) = ctx.getSharedPreferences("ai_tasks", 0).edit().apply { if (m == null) remove("book_$id") else putString("book_$id", m.id) }.apply()

    /** Where the first real chapter ends: the trial reading goes this far. */
    suspend fun firstPartEnd(id: String): Int {
        val intel = get(id)
        ensurePlan(id, intel)
        return intel.units.firstOrNull()?.end ?: 0
    }

    private suspend fun ensurePlan(id: String, intel: Intel) {
        if (intel.units.isNotEmpty()) return
        val ai = Ai.get(ctx)
        val book = Library.get(ctx).open(id)
        val override = bookModel(id)?.let { ai.resolve(it) }
        val budget = override?.let { ai.budgetWith(it) } ?: IntelPart.entries.minOf { ai.budgetFor(it.task) }
        val (t, a) = meta(id)
        lock.withLock { if (intel.units.isEmpty()) intel.units += plan(book, (budget * 0.85).toInt().coerceIn(1500, 14_000), t, a) }
        save(intel)
    }

    /** Reads on from where it stopped up to [upTo] (the reader's place). Runs in the background; [progress] shows how far. */
    fun update(id: String, upTo: Int, parts: Set<IntelPart> = IntelPart.entries.toSet()) {
        if (jobs[id]?.isActive == true) return
        jobs[id] = scope.launch {
            val ai = Ai.get(ctx)
            try {
                _progress.value = _progress.value + (id to IntelProgress(true, 0, 0))
                // a foreground service keeps reading when the app is minimized or the screen is off
                IntelService.start(ctx)
                val book = Library.get(ctx).open(id)
                val intel = get(id)
                ensurePlan(id, intel)
                val (bookTitle, author) = meta(id)
                val override = bookModel(id)?.let { ai.resolve(it) }
                val todo = intel.units.filter { it.start < upTo && it.doneTo < minOf(it.end, upTo) }
                var done = 0
                _progress.value = _progress.value + (id to IntelProgress(true, 0, todo.size))
                for (u in todo) {
                    if (!isActive) break
                    val to = minOf(u.end, upTo)
                    val text = (u.start until to).joinToString("\n") { book.blocks[it].text }.take(30_000)
                    // one request per model in use: tasks sharing a model are asked together
                    val byModel = if (override != null) mapOf(override to parts.toList()) else parts.groupBy { ai.effectiveModel(it.task) }
                    for ((m, group) in byModel) {
                        val t0 = group.first().task
                        val sys = system(group.toSet())
                        val user = prompt(intel, u, text.take(ai.budgetWith(m)), group.toSet(), author)
                        val reply = patiently(id, done, todo.size) { ai.completeWith(m, t0, sys, user, maxOut = 1800) }
                        lock.withLock { intel.spent += cost(m, sys.length + user.length, reply.length); intel.model = ai.nameOf(m) }
                        val json = parseJson(reply) ?: continue
                        lock.withLock { merge(intel, u.index, json, text, group.toSet(), author) }
                    }
                    lock.withLock { u.doneTo = to; IntelTidy.tidy(intel, bookTitle, author) }
                    save(intel)
                    done++
                    // every few parts the AI tidies up what it found: same people, same places, nameless folk
                    if (done % 3 == 0 || done == todo.size) runCatching { cleanup(id, intel, override, bookTitle, author) }
                        .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    _progress.value = _progress.value + (id to IntelProgress(true, done, todo.size))
                }
                _progress.value = _progress.value + (id to IntelProgress(false, done, todo.size))
            } catch (e: kotlinx.coroutines.CancellationException) {
                _progress.value = _progress.value - id
                throw e
            } catch (e: Throwable) {
                _progress.value = _progress.value + (id to IntelProgress(false, 0, 0, e.message ?: "Ошибка ИИ"))
            }
        }
    }

    /** Dollars for one request on [m] (0 on the phone); characters ≈ 3.2 per token for Russian. */
    private fun cost(m: ModelRef, inChars: Int, outChars: Int): Double {
        if (m.isLocal) return 0.0
        val id = if (m.isAuto) Ai.get(ctx).settings.api.let { if (it.ready) it.model else return 0.0 } else m.id.substringAfter(':')
        val (i, o) = price(id)
        return inChars / 3.2 / 1e6 * i + outChars / 3.2 / 1e6 * o
    }

    /** The AI's own tidy-up: a short request with just the names, no book text. */
    private suspend fun cleanup(id: String, intel: Intel, override: ModelRef?, bookTitle: String, author: String) {
        val ai = Ai.get(ctx)
        val (people, places, events) = lock.withLock {
            Triple(
                intel.people.values.sortedByDescending { it.mentions }.take(70).joinToString("\n") { "${it.name} | ${it.group.ifBlank { "-" }} | ${it.about.take(70)} | ${it.mentions}" },
                intel.places.keys.take(60).joinToString("; "),
                intel.visibleEvents().filter { !it.mine }.sortedByDescending { it.unit }.take(60).joinToString("\n") { "${it.id} | ч.${it.unit} | ${it.title}" },
            )
        }
        if (people.isBlank()) return
        val m = override ?: ai.effectiveModel(AiTask.MAP)
        val user = "Книга: «$bookTitle», автор $author.\nПЕРСОНАЖИ (имя | семья | кто | упоминаний):\n$people\n\nМЕСТА: $places\n\nСОБЫТИЯ (id | часть | событие):\n$events"
        val reply = ai.completeWith(m, AiTask.MAP, CLEANUP, user, maxOut = 900)
        lock.withLock { intel.spent += cost(m, CLEANUP.length + user.length, reply.length) }
        val o = parseJson(reply) ?: return
        fun JSONArray?.pairsOf() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONArray(it)?.takeIf { a -> a.length() >= 2 }?.let { a -> a.optString(0) to a.optString(1) } }
        fun JSONArray?.strs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        lock.withLock {
            // same person: keep the proper name, the descriptive one becomes an alias
            o.optJSONArray("same").pairsOf().forEach { (x, y) ->
                val a = intel.person(x)?.name ?: return@forEach; val b = intel.person(y)?.name ?: return@forEach
                if (a == b) return@forEach
                val pa = intel.people[a]!!; val pb = intel.people[b]!!
                val keepB = IntelRules.looksNameless(a) && !IntelRules.looksNameless(b) || (IntelRules.looksNameless(a) == IntelRules.looksNameless(b) && pb.mentions >= pa.mentions)
                if (keepB) IntelTidy.mergePeople(intel, a, b) else IntelTidy.mergePeople(intel, b, a)
            }
            o.optJSONArray("not_people").strs().forEach { n -> intel.person(n)?.takeIf { it.name.equals(n, true) }?.let { IntelTidy.notAPerson(intel, it.name) } }
            o.optJSONArray("minor").strs().forEach { n -> intel.people[n]?.minor = true }
            o.optJSONObject("family")?.let { f -> f.keys().forEach { n -> intel.people[n]?.let { p -> IntelRules.cleanGroup(f.optString(n)).takeIf { it.isNotBlank() }?.let { g -> p.group = IntelRules.matchFamily(g, intel.families) } } } }
            o.optJSONObject("sex")?.let { f -> f.keys().forEach { n -> intel.people[n]?.let { p -> f.optString(n).lowercase().takeIf { it == "m" || it == "f" }?.let { p.sex = it } } } }
            o.optJSONArray("same_places").pairsOf().forEach { (x, y) ->
                val a = intel.place(x)?.name ?: return@forEach; val b = intel.place(y)?.name ?: return@forEach
                if (a != b) { val keep = if ((intel.places[a]?.units?.size ?: 0) >= (intel.places[b]?.units?.size ?: 0)) a else b; IntelTidy.mergePlaces(intel, if (keep == a) b else a, keep) }
            }
            o.optJSONArray("not_places").strs().forEach { n -> intel.places[n]?.let { IntelTidy.notAPlace(intel, n) } }
            o.optJSONArray("same_events").let { arr ->
                if (arr != null) for (k in 0 until arr.length()) arr.optJSONArray(k)?.let { g ->
                    val ids = (0 until g.length()).map { g.optLong(it) }
                    val evs = intel.events.filter { it.id in ids && !it.mine && !it.gone }
                    if (evs.size >= 2) { val keep = evs.maxWith(compareBy<IEvent> { it.pinned }.thenBy { it.imp }.thenBy { it.text.length }); evs.filter { it !== keep }.forEach { it.gone = true } }
                }
            }
            IntelTidy.tidy(intel, bookTitle, author)
        }
        save(intel)
    }

    // ---- the reader's corrections (they also steer the AI from then on) ----
    suspend fun samePerson(id: String, from: String, into: String) = edit(id) { IntelTidy.mergePeople(it, from, into) }
    suspend fun notPerson(id: String, name: String) = edit(id) { IntelTidy.notAPerson(it, name) }
    suspend fun renamePerson(id: String, from: String, to: String) = edit(id) { i ->
        val t = to.trim(); if (t.isEmpty() || t == from) return@edit
        if (i.people.containsKey(t)) IntelTidy.mergePeople(i, from, t) else { IntelTidy.rename(i, from, t); i.samePeople[from] = t }
    }
    suspend fun setMinor(id: String, name: String, minor: Boolean) = edit(id) { it.people[name]?.minor = minor }
    suspend fun setFamily(id: String, name: String, family: String) = edit(id) { i ->
        val g = family.trim(); i.people[name]?.group = g
        if (g.isNotBlank() && i.families.none { it.equals(g, true) }) i.families += g
    }
    suspend fun samePlace(id: String, from: String, into: String) = edit(id) { IntelTidy.mergePlaces(it, from, into) }
    suspend fun notPlace(id: String, name: String) = edit(id) { IntelTidy.notAPlace(it, name) }
    suspend fun renameUnit(id: String, index: Int, title: String) = edit(id) { i -> i.units.getOrNull(index)?.let { u -> u.title = title.trim().ifBlank { u.title }; u.renamed = true } }

    /** «Перечитать начисто»: forget what the AI found (keeping the reader's corrections and own events), then read again. */
    suspend fun reread(id: String, model: ModelRef?, upTo: Int) {
        cancel(id)
        setBookModel(id, model)
        lock.withLock {
            val old = get0(id)
            val fresh = Intel(id).apply {
                samePeople += old.samePeople; notPeople += old.notPeople; samePlaces += old.samePlaces; notPlaces += old.notPlaces
                families += old.families; spent = old.spent
                events += old.events.filter { it.mine }
            }
            cache[id] = fresh
        }
        save(get(id))
        update(id, upTo)
    }

    private suspend fun get0(id: String): Intel = cache[id] ?: withContext(Dispatchers.IO) {
        runCatching { Intel.fromJson(id, JSONObject(file(id).readText())) }.getOrElse { Intel(id) }
    }

    fun cancel(id: String) { jobs.remove(id)?.cancel() }

    private fun foreground() = androidx.lifecycle.ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.STARTED)

    /**
     * One request, made to survive the app going to the background: Gemini Nano only answers while the app is on screen,
     * so then it waits for the app to come back and carries on; network hiccups get two more tries.
     */
    private suspend fun patiently(id: String, done: Int, total: Int, request: suspend () -> String): String {
        var tries = 0
        while (true) {
            try { return request() }
            catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Throwable) {
                if (!withContext(Dispatchers.Main) { foreground() }) {
                    _progress.value = _progress.value + (id to IntelProgress(true, done, total, paused = "Пауза: модель работает, только когда приложение открыто. Продолжу, когда вернёшься."))
                    while (!withContext(Dispatchers.Main) { foreground() }) kotlinx.coroutines.delay(1500)
                    _progress.value = _progress.value + (id to IntelProgress(true, done, total))
                    continue
                }
                if (++tries >= 3) throw e
                kotlinx.coroutines.delay(2500L * tries)
            }
        }
    }

    /** Rough price of reading the rest of the book in the cloud, in dollars (0 when everything runs on the phone). */
    suspend fun estimate(id: String, upTo: Int): Double {
        val ai = Ai.get(ctx)
        val intel = get(id)
        val book = Library.get(ctx).open(id)
        val left = (intel.readTo until upTo.coerceAtMost(book.blocks.size)).sumOf { book.blocks[it].text.length }
        val tokens = left / 3.2
        val cloudModels = IntelPart.entries.map { runCatching { ai.effectiveModel(it.task) }.getOrDefault(ModelRef("nano")) }.filter { !it.isLocal && !it.isAuto }.map { it.id }.distinct()
        return cloudModels.sumOf { m -> val (i, o) = price(m); tokens * 1.3 / 1e6 * i + tokens * 0.3 / 1e6 * o }
    }

    // ---- prompting ----
    /**
     * The request for one part. Ordered for the provider's prompt cache: what never changes (the schema) first,
     * then what only grows (known names, in order of appearance), and the new text last.
     */
    private fun system(parts: Set<IntelPart>): String = buildString {
        append(SYSTEM).append("\n\nВерни один JSON-объект только с этими ключами:\n")
        if (IntelPart.PEOPLE in parts) append(SCHEMA_PEOPLE)
        if (IntelPart.EVENTS in parts) append(SCHEMA_EVENTS)
        if (IntelPart.PLACES in parts) append(SCHEMA_PLACES)
        if (IntelPart.ENTRIES in parts) append(SCHEMA_ENTRIES)
        if (IntelPart.THEMES in parts) append(SCHEMA_THEMES)
        if (IntelPart.RECAP in parts) append(SCHEMA_RECAP)
    }

    private fun prompt(i: Intel, u: IUnit, text: String, parts: Set<IntelPart>, author: String): String = buildString {
        if (author.isNotBlank()) append("Автор книги (не персонаж): ").append(author).append("\n")
        if (IntelPart.PEOPLE in parts && i.families.isNotEmpty()) append("Семьи и стороны книги (поле g выбирай из них; новую добавляй, только если это действительно новая семья или сторона): ").append(i.families.joinToString("; ")).append("\n")
        if (i.notPeople.isNotEmpty()) append("НЕ персонажи, не добавляй: ").append(i.notPeople.take(40).joinToString("; ")).append("\n")
        if (i.samePeople.isNotEmpty()) append("Одни и те же люди: ").append(i.samePeople.entries.take(40).joinToString("; ") { "${it.key} = ${it.value}" }).append("\n")
        if (IntelPart.PLACES in parts && i.notPlaces.isNotEmpty()) append("НЕ места, не добавляй: ").append(i.notPlaces.take(40).joinToString("; ")).append("\n")
        val known = i.people.values.sortedByDescending { it.mentions }.take(50).sortedWith(compareBy({ it.first }, { it.name }))
        if (known.isNotEmpty()) append("Уже известные персонажи (пиши имена ровно так): ").append(known.joinToString("; ") { it.name + if (it.aliases.isEmpty()) "" else " (" + it.aliases.take(3).joinToString(", ") + ")" }).append("\n")
        if (IntelPart.ENTRIES in parts && i.entries.isNotEmpty()) append("Уже в справочнике: ").append(i.entries.keys.take(60).joinToString("; ")).append("\n")
        if (IntelPart.THEMES in parts && i.themes.isNotEmpty()) append("Известные темы и образы: ").append(i.themes.keys.joinToString("; ")).append("\n")
        if (IntelPart.PLACES in parts && i.places.isNotEmpty()) append("Известные места: ").append(i.places.keys.take(40).joinToString("; ")).append("\n")
        append("\nЧасть: «").append(u.title).append("»\nТЕКСТ:\n").append(text).append("\n\nОтветь JSON-объектом по схеме.")
    }

    private fun parseJson(s: String): JSONObject? {
        val a = s.indexOf('{'); val b = s.lastIndexOf('}')
        if (a < 0 || b <= a) return null
        val body = s.substring(a, b + 1)
        return runCatching { JSONObject(body) }.getOrNull()
            ?: runCatching { JSONObject(body.replace(Regex(",\\s*([}\\]])"), "$1")) }.getOrNull()
    }

    private fun count(text: String, name: String): Int {
        val stem = name.lowercase().split(' ').first().let { it.take(maxOf(3, it.length - 2)) }
        if (stem.length < 3) return 0
        var n = 0; var at = 0; val low = text.lowercase()
        while (true) { val k = low.indexOf(stem, at); if (k < 0) break; n++; at = k + stem.length }
        return n
    }

    private fun canonical(i: Intel, raw: String): String {
        val n = raw.trim().trim('«', '»', '"', '.')
        if (n.isEmpty()) return n
        i.people[n]?.let { return it.name }
        i.people.values.firstOrNull { p -> p.aliases.any { it.equals(n, true) } }?.let { return it.name }
        val words = n.lowercase().split(' ').filter { it.length > 2 }.toSet()
        val hits = i.people.values.filter { p -> val pw = p.name.lowercase().split(' ').toSet(); words.isNotEmpty() && (pw.containsAll(words) || words.containsAll(pw)) }
        return if (hits.size == 1) hits[0].name.also { if (!it.equals(n, true)) hits[0].aliases += n } else n
    }

    private fun merge(i: Intel, unit: Int, o: JSONObject, text: String, parts: Set<IntelPart>, author: String) {
        fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        fun JSONArray?.strs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        if (IntelPart.PEOPLE in parts) {
            o.optJSONArray("people").objs().forEach { p ->
                val name = canonical(i, p.optString("n")); if (name.length < 2) return@forEach
                if (name in i.notPeople || IntelRules.isAuthor(name, author)) return@forEach
                val have = i.people[name]
                val m = count(text, name)
                val g = IntelRules.matchFamily(IntelRules.cleanGroup(p.optString("g")), i.families)
                val sex = p.optString("sx").lowercase().takeIf { it == "m" || it == "f" } ?: ""
                if (have == null) i.people[name] = IPerson(name, g, p.optString("a"), p.optJSONArray("al").strs().toMutableSet(), unit, m, mutableSetOf(unit), p.optString("sc"), sex = sex)
                else {
                    have.units += unit; have.mentions += m
                    if (have.group.isBlank()) have.group = g
                    if (have.sex.isBlank()) have.sex = sex
                    if (p.optString("a").length > have.about.length && have.about.length < 40) have.about = p.optString("a")
                    have.aliases += p.optJSONArray("al").strs().filter { !it.equals(name, true) }
                }
            }
            o.optJSONArray("rels").objs().forEach { r ->
                val a = canonical(i, r.optString("a")); val b = canonical(i, r.optString("b"))
                if (a == b || a !in i.people || b !in i.people) return@forEach
                val label = r.optString("l").trim()
                val kind = r.optString("k").lowercase().takeIf { it in IntelRules.KINDS } ?: IntelRules.kindFromLabel(label, r.optString("t"))
                if (kind == "other" && (label.isBlank() || !IntelRules.isTie(label))) return@forEach
                val type = IntelRules.styleOf(kind)
                val old = i.rels.filter { (it.a == a && it.b == b || it.a == b && it.b == a) && it.until == null }
                // the same tie seen from either side is one tie
                if (old.any { it.kind == kind && it.a == a || it.kind == IntelRules.inverse(kind) && it.a == b }) return@forEach
                if (old.any { it.mine && it.type == type }) return@forEach
                // a changed relation ends the old one here (невеста → жена, друг → враг)
                old.filter { !it.mine && (it.type == type || setOf(it.type, type) == setOf("friend", "enemy") || setOf(it.type, type) == setOf("love", "enemy")) }.forEach { it.until = unit }
                i.rels += IRel(a, b, label, type, unit, kind = kind)
            }
        }
        if (IntelPart.EVENTS in parts) o.optJSONArray("events").objs().forEach { e ->
            val title = e.optString("t").trim(); if (title.isBlank()) return@forEach
            if (i.events.any { it.unit == unit && it.title.equals(title, true) }) return@forEach
            i.events += IEvent(System.nanoTime(), unit, title, e.optString("d"), e.optString("k").takeIf { it in EVENT_TYPES } ?: "turn",
                e.optInt("i", 2).coerceIn(1, 3), e.optJSONArray("p").strs().map { canonical(i, it) }, e.optString("date"),
                if (e.isNull("y")) null else e.optDouble("y").takeIf { !it.isNaN() })
        }
        if (IntelPart.PLACES in parts) o.optJSONArray("places").objs().forEach { p ->
            var name = p.optString("n").trim(); if (name.length < 2 || i.people.containsKey(name)) return@forEach
            i.samePlaces[name]?.let { name = it }
            if (name in i.notPlaces || IntelRules.isGenericPlace(name)) return@forEach
            val have = i.place(name)
            if (have == null) i.places[name] = IPlace(name, p.optString("a"), mutableSetOf(unit), p.optJSONArray("p").strs().map { canonical(i, it) }.toMutableSet())
            else { have.units += unit; have.people += p.optJSONArray("p").strs().map { canonical(i, it) } }
        }
        if (IntelPart.ENTRIES in parts) o.optJSONArray("glossary").objs().forEach { g ->
            val name = g.optString("n").trim(); if (name.length < 2 || i.person(name)?.name?.equals(name, true) == true) return@forEach
            val have = i.entries.values.firstOrNull { it.name.equals(name, true) || it.aliases.any { a -> a.equals(name, true) } }
            val m = count(text, name)
            val snippet = text.lowercase().indexOf(name.lowercase().take(maxOf(3, name.length - 2))).takeIf { it >= 0 }?.let { k ->
                text.substring(maxOf(0, k - 60), minOf(text.length, k + 100)).replace('\n', ' ').trim() }
            if (have == null) i.entries[name] = IEntry(name, g.optString("s").takeIf { it in SECTIONS } ?: "idea", g.optJSONArray("al").strs().toMutableSet(), g.optString("a"),
                unit, maxOf(1, m), g.optJSONArray("r").strs().toMutableSet(), g.optJSONArray("p").strs().map { canonical(i, it) }.toMutableSet(),
                snippet?.let { mutableListOf(unit to "…$it…") } ?: ArrayList())
            else { have.mentions += m; if (snippet != null && have.snippets.size < 6) have.snippets += unit to "…$snippet…" }
        }
        if (IntelPart.THEMES in parts) o.optJSONArray("themes").objs().forEach { t ->
            val name = t.optString("n").trim(); if (name.length < 2) return@forEach
            val motif = t.optString("k").lowercase() == "motif"
            val have = i.themes.values.firstOrNull { it.name.equals(name, true) } ?: ITheme(IntelRules.cap(name), motif, t.optString("d"), HashMap(), ArrayList(), HashSet()).also { i.themes[it.name] = it }
            have.weight[unit] = t.optInt("w", 1).coerceIn(0, 3)
            t.optString("x").takeIf { it.isNotBlank() }?.let { if (have.moments.size < 12) have.moments += unit to it }
            have.people += t.optJSONArray("p").strs().map { canonical(i, it) }
        }
        if (IntelPart.RECAP in parts) o.optJSONObject("recap")?.let { r ->
            val z = r.optJSONObject("q")?.let { q -> val opts = q.optJSONArray("o").strs(); if (opts.size >= 2) IQuiz(q.optString("q"), opts, 0) else null }
            i.recaps[unit] = IRecap(unit, r.optString("line"), r.optString("kid"), r.optString("d"), r.optJSONArray("who").strs().map { canonical(i, it) },
                r.optJSONArray("ch").strs(), r.optString("open"), r.optString("key"), r.optString("quote").takeIf { q -> q.length in 8..220 && text.contains(q.take(20)) } ?: "", z)
        }
    }

    companion object {
        val TYPES = setOf("family", "love", "friend", "enemy", "other")
        val EVENT_TYPES = setOf("meet", "love", "family", "battle", "death", "conflict", "turn")
        val SECTIONS = setOf("place", "idea", "thing", "org", "beast", "word")
        /** Input / output price per million tokens for known cloud models. */
        fun price(model: String): Pair<Double, Double> {
            val m = model.lowercase()
            return when {
                "4.1-nano" in m -> .10 to .40; "4.1-mini" in m -> .40 to 1.60; "4o-mini" in m -> .15 to .60; "gpt-4.1" in m -> 2.0 to 8.0
                "flash-lite" in m -> .10 to .40; "flash" in m -> .30 to 2.50; "haiku" in m -> 1.0 to 5.0; "nano" in m -> .05 to .40; "mini" in m -> .25 to 2.0
                else -> 1.0 to 4.0
            }
        }
        private const val SYSTEM = "Ты помогаешь читателю книги. Тебе дают кусок текста книги. Отвечай ТОЛЬКО одним JSON-объектом без пояснений и без markdown. " +
            "Пиши по-русски. Используй только то, что есть в этом куске и в списке уже известного; не забегай вперёд сюжета и не выдумывай. " +
            "Имена персонажей пиши в полной форме, как в списке известных; новых добавляй, только если они действуют или важны."
        private const val SCHEMA_PEOPLE = "\"people\": [{\"n\":\"Полное имя, как в книге\",\"sx\":\"m|f\",\"g\":\"ФАМИЛИЯ рода или сторона: «Аудиторе», «Пацци», «шайка Вьери», «Медичи». НЕ роль: не «друг», «слуга», «доктор», «семья»; если ни к кому не относится — пусто\",\"a\":\"кто это, одна фраза (роль пиши сюда)\",\"al\":[\"другие имена и прозвища, в т.ч. «мать Эцио»\"],\"sc\":\"если появляется впервые — сцена появления одной фразой\"}]. Только люди с именем, которые действуют; безымянных («незнакомец», «стражник») и автора книги не добавляй,\n" +
            "\"rels\": [{\"a\":\"Имя\",\"b\":\"Имя\",\"k\":\"кем b приходится a: parent|child|sibling|spouse|betrothed|love|relative|friend|ally|mentor|student|master|servant|colleague|rival|enemy|other\",\"l\":\"только для other: 1–3 слова\"}]. Пример: отец Эцио — Джованни → {\"a\":\"Эцио Аудиторе\",\"b\":\"Джованни Аудиторе\",\"k\":\"parent\"}. «Упоминает», «говорит о» — не связь,\n"
        private const val SCHEMA_EVENTS = "\"events\": [{\"t\":\"событие, до 8 слов\",\"d\":\"1–2 предложения\",\"k\":\"meet|love|family|battle|death|conflict|turn\",\"i\":1-3 (важность),\"p\":[\"участники\"],\"date\":\"когда в мире книги, только если ясно из текста, иначе пусто\",\"y\":год числом или null}]. Каждое событие один раз, без пересказа одного и того же разными словами,\n"
        private const val SCHEMA_PLACES = "\"places\": [{\"n\":\"место с собственным названием («палаццо Веккьо», «река Арно»); не общие слова вроде «сад», «улица», «башня»\",\"a\":\"что это, одна фраза\",\"p\":[\"кто там бывает в этом куске\"]}],\n"
        private const val SCHEMA_ENTRIES = "\"glossary\": [{\"n\":\"понятие, предмет, организация, существо, место или трудное слово (не люди)\",\"s\":\"place|idea|thing|org|beast|word\",\"a\":\"определение одной-двумя фразами\",\"al\":[\"другие названия\"],\"r\":[\"связанные понятия\"],\"p\":[\"связанные персонажи\"]}],\n"
        private const val SCHEMA_THEMES = "\"themes\": [{\"n\":\"тема или повторяющийся образ (1–3 слова)\",\"k\":\"theme — идея (месть, власть, семья) | motif — повторяющийся предмет или образ (кольцо, птица, огонь)\",\"w\":1-3 насколько сильно звучит,\"d\":\"что это в книге, одна фраза\",\"x\":\"конкретная сцена этого куска, где тема звучит, одна фраза (не «упоминается в тексте»)\",\"p\":[\"связанные персонажи\"]}],\n"
        private const val SCHEMA_RECAP = "\"recap\": {\"line\":\"суть куска одной фразой\",\"kid\":\"то же простыми словами для ребёнка\",\"d\":\"пересказ 3–5 предложений\",\"who\":[\"кто впервые появился\"],\"ch\":[\"что изменилось, коротко\"],\"open\":\"открытый вопрос, который оставляет кусок\",\"key\":\"ключевой момент, до 8 слов\",\"quote\":\"одна короткая дословная цитата из текста\",\"q\":{\"q\":\"вопрос на понимание\",\"o\":[\"верный ответ\",\"неверный\",\"неверный\"]}}\n"

        private const val CLEANUP = "Ты наводишь порядок в списках по книге. Отвечай ТОЛЬКО одним JSON-объектом без markdown. Ключи:\n" +
            "\"same\": [[\"имя\",\"имя\"]] — один и тот же человек под разными именами («мать Эцио» и «Мария Аудиторе»),\n" +
            "\"not_people\": [\"имя\"] — не персонажи (автор книги, предметы, группы),\n" +
            "\"minor\": [\"имя\"] — безымянные и проходные фигуры,\n" +
            "\"family\": {\"имя\":\"фамилия рода или сторона\"} — только где семья указана неверно или пусто, но ясна,\n" +
            "\"sex\": {\"имя\":\"m|f\"} — где ясно,\n" +
            "\"same_places\": [[\"место\",\"место\"]] — одно и то же место,\n" +
            "\"not_places\": [\"место\"] — общие слова, а не места («сад», «камера»),\n" +
            "\"same_events\": [[id, id]] — одно событие, записанное несколько раз.\n" +
            "Если нечего исправлять — пустые списки. Ничего не выдумывай."

        @Volatile private var instance: IntelRepo? = null
        fun get(ctx: Context): IntelRepo = instance ?: synchronized(this) { instance ?: IntelRepo(ctx.applicationContext).also { instance = it } }
    }
}
