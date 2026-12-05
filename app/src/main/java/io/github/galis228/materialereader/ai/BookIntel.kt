package io.github.galis228.materialereader.ai

import android.content.Context
import io.github.galis228.materialereader.data.Library
import io.github.galis228.materialereader.parse.Block
import io.github.galis228.materialereader.parse.ParsedBook
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
              var minor: Boolean = false,
              /** A real or famous figure the book only mentions (Сартр, Хуфу): not a character of the story. */
              var cameo: Boolean = false,
              /** Shown from an earlier volume of the series: that volume's title (not saved). */
              var vol: String = "")
/**
 * A tie: [b] is [kind] of [a] («Джованни» is "parent" of «Эцио»). The app words it from either side, so no direction mix-ups.
 * [label] is only used for "other" (and old data). [type] is the line style family derived from [kind].
 */
class IRel(var a: String, var b: String, var label: String, var type: String, val from: Int, var until: Int? = null, var mine: Boolean = false, var kind: String = "")
class IEvent(val id: Long, var unit: Int, var title: String, var text: String, var type: String, var imp: Int, val people: List<String>,
             var date: String, var year: Double?, var mine: Boolean = false, var pinned: Boolean = false, var gone: Boolean = false, var vol: String = "")
class IPlace(val name: String, var about: String, val units: MutableSet<Int>, val people: MutableSet<String>, val aliases: MutableSet<String> = HashSet(), var vol: String = "")
class IEntry(val name: String, var section: String, val aliases: MutableSet<String>, var def: String, var first: Int, var mentions: Int,
             val related: MutableSet<String>, val people: MutableSet<String>, val snippets: MutableList<Pair<Int, String>>, var mine: Boolean = false, var vol: String = "")
class ITheme(val name: String, var motif: Boolean, var desc: String, val weight: MutableMap<Int, Int>, val moments: MutableList<Pair<Int, String>>, val people: MutableSet<String>)
class IQuiz(val q: String, val options: List<String>, val right: Int)
class IRecap(val unit: Int, var line: String, var kid: String, var details: String, val who: List<String>, val changes: List<String>,
             var open: String, var moment: String, var quote: String, var quiz: IQuiz?, var updatedAt: Long = System.currentTimeMillis())
/** A stretch of the book read in one request: one or more chapters. [doneTo] is how far it has been read (exclusive block). */
class IUnit(val index: Int, var title: String, val start: Int, val end: Int, var doneTo: Int = start, var renamed: Boolean = false)

/** What an earlier volume of the series told: its title and number, and the recap of each part. */
class PastVolume(val bookId: String, val title: String, val index: Float, val recaps: List<Pair<String, String>>, val people: Int, val events: Int)

/** The card of a narrator whose name isn't known. */
const val NARRATOR = "Рассказчик"

class Intel(val bookId: String) {
    val units = ArrayList<IUnit>()
    val people = LinkedHashMap<String, IPerson>()
    val rels = ArrayList<IRel>()
    val events = ArrayList<IEvent>()
    val places = LinkedHashMap<String, IPlace>()
    val entries = LinkedHashMap<String, IEntry>()
    val themes = LinkedHashMap<String, ITheme>()
    val recaps = HashMap<Int, IRecap>()
    /** "first" when the book is told by an «я»; [narrator] is that person's card («Рассказчик» until a name is heard). */
    var pov = ""
    var narrator = ""
    /** The part where the narrator's name was first heard: before it, screens still say «Рассказчик». */
    var narratorNamedAt = -1
    /** Earlier volumes of the series shown with this one (not saved): each volume and its recaps, part by part. */
    val past = ArrayList<PastVolume>()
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
    /** A book without families: people are sorted into groups by meaning, and the tab is called «Группы». */
    /** Where and when the book is set (medieval, modern, space…): the places map is drawn in its style; "" = not known yet. */
    var setting = ""
    /** Which version of the quality check this book has had: a newer app checks old books once more. */
    var qualityVersion = 0
    var groupsMode = false
    /** Names from the text already checked by the quality pass (people or not), so they aren't asked about again. */
    val checked = HashSet<String>()
    var updatedAt = 0L
    /** Read up to (exclusive block) — nothing here comes from further on. */
    /**
     * Forgets everything past [block] (the reader's place) in this copy: screens show nothing the reader hasn't reached,
     * even when the AI has read further. Returns true if something was hidden.
     */
    fun cutAt(block: Int): Boolean {
        val u = units.indexOfLast { it.start <= block }.coerceAtLeast(0)
        if (units.none { it.index > u && it.doneTo > it.start }) return false
        units.forEach { if (it.index > u) it.doneTo = it.start }
        people.values.removeAll { it.first > u }
        people.values.forEach { p -> p.units.removeAll { it > u } }
        rels.removeAll { it.from > u || it.a !in people || it.b !in people }
        rels.forEach { r -> r.until?.let { if (it > u) r.until = null } }
        events.removeAll { it.unit > u }
        places.values.forEach { p -> p.units.removeAll { it > u } }
        places.values.removeAll { it.units.isEmpty() }
        entries.values.removeAll { it.first > u }
        entries.values.forEach { e -> e.snippets.removeAll { it.first > u } }
        themes.values.forEach { t -> t.weight.keys.removeAll { it > u }; t.moments.removeAll { it.first > u } }
        themes.values.removeAll { it.weight.isEmpty() && it.moments.isEmpty() }
        recaps.keys.removeAll { it > u }
        if (narrator.isNotBlank() && narratorNamedAt > u && narrator in people && NARRATOR !in people) { IntelTidy.rename(this, narrator, NARRATOR); narrator = NARRATOR }
        return true
    }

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
        put("v", 3); put("updated", updatedAt); put("spent", spent); put("model", model); put("gm", groupsMode); put("st", setting); put("qv", qualityVersion); put("pov", pov); put("nar", narrator); put("nat", narratorNamedAt); put("ck", JSONArray(checked.toList()))
        put("fam", JSONArray(families))
        put("sameP", JSONObject(samePeople as Map<*, *>)); put("notP", JSONArray(notPeople.toList()))
        put("sameL", JSONObject(samePlaces as Map<*, *>)); put("notL", JSONArray(notPlaces.toList()))
        put("units", JSONArray(units.map { JSONObject().put("i", it.index).put("t", it.title).put("s", it.start).put("e", it.end).put("d", it.doneTo).put("rn", it.renamed) }))
        put("people", JSONArray(people.values.map { p -> JSONObject().put("n", p.name).put("g", p.group).put("a", p.about).put("al", JSONArray(p.aliases.toList()))
            .put("f", p.first).put("m", p.mentions).put("u", JSONArray(p.units.toList())).put("sc", p.scene).put("note", p.note).put("sx", p.sex).put("mn", p.minor).put("cm", p.cameo) }))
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
            groupsMode = o.optBoolean("gm"); setting = o.optString("st"); qualityVersion = o.optInt("qv"); pov = o.optString("pov"); narrator = o.optString("nar"); narratorNamedAt = o.optInt("nat", -1); checked += o.optJSONArray("ck").strings()
            o.optJSONObject("sameP")?.let { m -> m.keys().forEach { k -> samePeople[k] = m.optString(k) } }
            notPeople += o.optJSONArray("notP").strings()
            o.optJSONObject("sameL")?.let { m -> m.keys().forEach { k -> samePlaces[k] = m.optString(k) } }
            notPlaces += o.optJSONArray("notL").strings()
            o.optJSONArray("units")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { u -> units += IUnit(u.getInt("i"), u.optString("t"), u.getInt("s"), u.getInt("e"), u.optInt("d", u.getInt("s")), u.optBoolean("rn")) } }
            o.optJSONArray("people")?.let { a -> for (i in 0 until a.length()) a.getJSONObject(i).let { p ->
                people[p.getString("n")] = IPerson(p.getString("n"), p.optString("g"), p.optString("a"), p.optJSONArray("al").strings().toMutableSet(), p.optInt("f"), p.optInt("m"),
                    p.optJSONArray("u").ints().toMutableSet(), p.optString("sc"), p.optString("note"), p.optString("sx"), p.optBoolean("mn"), p.optBoolean("cm")) } }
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
    private val jobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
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
        repairIfOld(id, get(id))
        if (!series || !seriesMemory || !wholeSeries(id)) return@withContext me
        combine(me, previousVolumes(id).map { copy(it) })
    }

    /** Applies a user's change (a note, a fixed relation, an own event…) to the live intel and saves it. */
    suspend fun edit(id: String, change: (Intel) -> Unit) { val i = get(id); lock.withLock { change(i) }; save(i) }

    suspend fun save(i: Intel) = withContext(Dispatchers.IO) {
        // a stale copy (the book was re-read or forgotten meanwhile) must not overwrite the current one
        // (also after a restore, when nothing is cached: the copy in memory is from before)
        if (cache[i.bookId] !== i) return@withContext
        i.updatedAt = System.currentTimeMillis()
        val text = lock.withLock { i.toJson().toString() }
        fileLock.withLock {
            val tmp = File(dir, "${i.bookId}.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file(i.bookId))) { file(i.bookId).delete(); tmp.renameTo(file(i.bookId)) }
        }
        _version.value++
    }

    /** After a backup is restored: what is in memory is from before, so it is dropped (running readings stop) and read from disk again. */
    fun reloadAll() {
        jobs.values.forEach { it.cancel() }; jobs.clear()
        cache.clear(); _progress.value = emptyMap(); _version.value++
    }

    /** Screens reload (a display setting changed). */
    fun touch() { _version.value++ }

    fun forget(id: String) {
        jobs.remove(id)?.cancel(); cache[id] = Intel(id) // an empty one, so a stopping job cannot write the old data back
        dir.listFiles()?.filter { it.name.startsWith("$id.") }?.forEach { it.delete() }
        _progress.update { it - id }
        _version.value++
    }

    /** Earlier volumes of the same series, oldest first. */
    fun previousVolumes(id: String): List<String> {
        val lib = Library.get(ctx)
        val e = lib.entry(id) ?: return emptyList()
        if (e.series.isBlank()) return emptyList()
        val order = lib.seriesBooks(e.series)
        val at = order.indexOfFirst { it.id == id }
        return if (at <= 0) emptyList() else order.take(at).map { it.id }.filter { file(it).exists() }
    }

    /** The reader's choice for a book: screens show the whole series (default) or only this book. */
    fun wholeSeries(id: String) = ctx.getSharedPreferences("ai_tasks", 0).getBoolean("series_all_$id", true)
    fun setWholeSeries(id: String, on: Boolean) { ctx.getSharedPreferences("ai_tasks", 0).edit().putBoolean("series_all_$id", on).apply(); _version.value++ }

    /**
     * The same intel with what earlier volumes of the series knew, when "remember past volumes" is on.
     * Earlier volumes' people, places, entries and themes come first; their parts get index -1.
     */
    private fun combine(me: Intel, prev: List<Intel>): Intel {
        if (prev.isEmpty()) return me
        val lib = Library.get(ctx)
        val id = me.bookId
        val out = Intel(id)
        out.units += me.units
        out.families += me.families
        out.setting = me.setting; out.groupsMode = me.groupsMode
        prev.forEach { o ->
            val e = lib.entry(o.bookId)
            val vt = e?.title ?: "прошлый том"
            o.people.values.forEach { p ->
                // the same person under another of their names: keep the first volume's name
                val same = out.people[p.name] ?: out.people.values.firstOrNull { q -> q.aliases.any { it.equals(p.name, true) } || p.aliases.any { it.equals(q.name, true) } }
                if (same == null) out.people[p.name] = IPerson(p.name, p.group, p.about, p.aliases.toMutableSet(), -1, p.mentions, mutableSetOf(-1), p.scene, p.note, p.sex, p.minor, p.cameo, vt)
                else { same.mentions += p.mentions; same.aliases += p.aliases; if (p.about.isNotBlank()) same.about = p.about; if (p.group.isNotBlank()) same.group = p.group }
            }
            o.rels.forEach { r -> out.rels += IRel(r.a, r.b, r.label, r.type, -1, null, r.mine, r.kind) }
            o.visibleEvents().filter { it.imp >= 2 || it.pinned || it.mine }.forEach { ev ->
                out.events += IEvent(ev.id * 31 + o.bookId.hashCode(), -1, ev.title, ev.text, ev.type, ev.imp, ev.people, ev.date, ev.year, ev.mine, false, false, vt)
            }
            o.places.values.forEach { p -> out.places.getOrPut(p.name) { IPlace(p.name, p.about, mutableSetOf(-1), p.people.toMutableSet(), p.aliases.toMutableSet(), vt) } }
            o.entries.values.forEach { en -> out.entries.getOrPut(en.name) { IEntry(en.name, en.section, en.aliases.toMutableSet(), en.def, -1, en.mentions, en.related.toMutableSet(), en.people.toMutableSet(), ArrayList(), en.mine, vt) } }
            o.families.forEach { if (it !in out.families) out.families += it }
            out.past += PastVolume(o.bookId, vt, e?.seriesIndex ?: 0f,
                o.recaps.values.sortedBy { it.unit }.map { r -> (o.units.getOrNull(r.unit)?.title ?: "") to r.line }, o.people.values.count { !it.minor }, o.visibleEvents().size)
        }
        // this book: a person known from before keeps one card, under the name the series already uses
        fun prevName(n: String): String = out.people[n]?.name ?: out.people.values.firstOrNull { q -> q.vol.isNotEmpty() && q.aliases.any { it.equals(n, true) } }?.name ?: n
        val rename = me.people.keys.associateWith { prevName(it) }
        me.people.values.forEach { p ->
            val q = out.people[rename[p.name]!!]
            if (q == null) out.people[p.name] = p
            else { q.units.remove(-1); q.units += p.units; q.units += -1; q.first = minOf(q.first, p.first); q.mentions += p.mentions; q.aliases += p.aliases
                if (p.name != q.name) q.aliases += p.name; if (p.about.isNotBlank()) q.about = p.about; if (p.group.isNotBlank()) q.group = p.group; q.minor = q.minor && p.minor }
        }
        fun rn(n: String) = rename[n] ?: n
        me.rels.forEach { r -> out.rels += IRel(rn(r.a), rn(r.b), r.label, r.type, r.from, r.until, r.mine, r.kind) }
        me.events.forEach { ev -> out.events += if (ev.people.any { rn(it) != it }) IEvent(ev.id, ev.unit, ev.title, ev.text, ev.type, ev.imp, ev.people.map(::rn), ev.date, ev.year, ev.mine, ev.pinned, ev.gone) else ev }
        me.places.values.forEach { p -> out.places[p.name]?.let { q -> q.units += p.units; q.people += p.people.map(::rn) } ?: run { out.places[p.name] = p } }
        me.entries.values.forEach { en -> out.entries[en.name]?.let { q -> q.mentions += en.mentions; q.snippets += en.snippets; q.first = minOf(q.first, en.first); if (en.def.isNotBlank()) q.def = en.def } ?: run { out.entries[en.name] = en } }
        out.themes.putAll(me.themes); out.recaps.putAll(me.recaps)
        out.samePeople.putAll(me.samePeople); out.notPeople += me.notPeople; out.samePlaces.putAll(me.samePlaces); out.notPlaces += me.notPlaces
        out.spent = me.spent; out.model = me.model
        return out
    }

    /** What the AI knows from earlier volumes, as lines for its request: so it calls the same people by the same names. */
    private suspend fun seriesNote(id: String): String {
        if (!seriesMemory) return ""
        val prev = previousVolumes(id).mapNotNull { runCatching { get(it) }.getOrNull() }
        if (prev.isEmpty()) return ""
        val people = LinkedHashMap<String, IPerson>()
        prev.forEach { o -> lock.withLock { o.people.values.filter { !it.minor && !it.cameo }.forEach { p -> people.putIfAbsent(p.name, p) } } }
        if (people.isEmpty()) return ""
        val list = people.values.sortedByDescending { it.mentions }.take(45)
        val fams = prev.flatMap { it.families }.distinct().take(20)
        return buildString {
            append("Это продолжение серии. Из прошлых томов уже известны (если это те же люди — пиши имена ровно так, не заводи новых): ")
            append(list.joinToString("; ") { p -> p.name + (if (p.aliases.isEmpty()) "" else " (" + p.aliases.take(3).joinToString(", ") + ")") + (if (p.group.isBlank()) "" else " [${p.group}]") })
            append("\n")
            if (fams.isNotEmpty()) append("Семьи и стороны из прошлых томов: ").append(fams.joinToString("; ")).append("\n")
        }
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
        // a giant chapter (a book without a table of contents) is cut at the headings found in its text;
        // a piece with no heading is named by its first words, not «Глава 1 (25/25)»
        fun isHead(b: Int) = isHead(book, b)
        fun nameAt(b: Int) = nameAt(book, b)
        return out.flatMap { u ->
            val len = (u.start until minOf(u.end, book.blocks.size)).sumOf { book.blocks[it].text.length }
            if (len <= target * 2) listOf(u) else {
                val heads = (u.start + 1 until u.end).filter { isHead(it) }
                val bounds = (listOf(u.start) + heads + u.end).distinct().sorted()
                val sections = bounds.zipWithNext()
                val pieces = ArrayList<Pair<Int, Int>>()
                if (heads.isNotEmpty()) {
                    var st = sections.first().first; var acc = 0
                    for ((k, sec) in sections.withIndex()) {
                        acc += (sec.first until sec.second).sumOf { book.blocks[it].text.length }
                        if (acc >= target || k == sections.lastIndex) { pieces += st to sec.second; st = sec.second; acc = 0 }
                    }
                }
                // still too big, or no headings at all: cut by size
                val cut = pieces.ifEmpty { listOf(u.start to u.end) }.flatMap { (s0, e0) ->
                    val l = (s0 until e0).sumOf { book.blocks[it].text.length }
                    if (l <= target * 2) listOf(s0 to e0) else {
                        val ps = ArrayList<Pair<Int, Int>>(); var st = s0; var acc = 0
                        for (bl in s0 until e0) { acc += book.blocks[bl].text.length; if (acc >= target || bl == e0 - 1) { ps += st to bl + 1; st = bl + 1; acc = 0 } }
                        ps
                    }
                }
                cut.mapIndexed { k, (s0, e0) -> IUnit(0, if (k == 0 && !isHead(s0)) u.title else nameAt(s0), s0, e0) }
            }
        }.mapIndexed { i, u -> IUnit(i, u.title, u.start, u.end, u.start) }
    }

    private fun isHead(book: ParsedBook, b: Int): Boolean {
        val bl = book.blocks[b]
        if (bl.kind == Block.Kind.SEPARATOR || bl.kind == Block.Kind.HEADING) return true
        if (bl.kind != Block.Kind.PARAGRAPH) return false
        return TextFacts.looksLikeHeading(bl.text, book.blocks.getOrNull(b + 1)?.text?.length ?: 0)
    }
    private fun nameAt(book: ParsedBook, b: Int): String {
        val t = book.blocks[b].text.trim()
        if (isHead(book, b) && t.any { it.isLetterOrDigit() }) return IntelRules.cap(t.take(60).lowercase().let { l -> if (t.filter { it.isLetter() }.all { it.isUpperCase() }) l else t.take(60) })
        val first = (b until minOf(book.blocks.size, b + 6)).firstOrNull { k -> book.blocks[k].kind == Block.Kind.PARAGRAPH && !isHead(book, k) && book.blocks[k].text.length > 20 } ?: b
        return TextFacts.firstWords(book.blocks[first].text, 4).ifBlank { "Продолжение" }
    }

    /** Parts named «Глава 1 (25/25)» by an older version get a real name: a heading or their first words. */
    private fun retitle(book: ParsedBook, intel: Intel) {
        intel.units.forEach { u -> if (!u.renamed && Regex("\\(\\d+/\\d+\\)$").containsMatchIn(u.title) && u.start in book.blocks.indices) u.title = nameAt(book, u.start) }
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
    @Synchronized fun update(id: String, upTo: Int, parts: Set<IntelPart> = IntelPart.entries.toSet()) {
        if (jobs[id]?.isActive == true) return
        jobs[id] = scope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val ai = Ai.get(ctx)
            try {
                _progress.update { it + (id to IntelProgress(true, 0, 0)) }
                // a foreground service keeps reading when the app is minimized or the screen is off
                IntelService.start(ctx)
                val book = Library.get(ctx).open(id)
                val intel = get(id)
                ensurePlan(id, intel)
                lock.withLock { retitle(book, intel) }
                val (bookTitle, author) = meta(id)
                val override = bookModel(id)?.let { ai.resolve(it) }
                val todo = intel.units.filter { it.start < upTo && it.doneTo < minOf(it.end, upTo) }
                val series = seriesNote(id)
                var done = 0
                _progress.update { it + (id to IntelProgress(true, 0, todo.size)) }
                for (u in todo) {
                    if (!isActive) break
                    val to = minOf(u.end, upTo)
                    val text = (u.start until minOf(to, book.blocks.size)).joinToString("\n") { book.blocks[it].text }.take(30_000)
                    // one request per model in use: tasks sharing a model are asked together
                    val byModel = if (override != null) mapOf(override to parts.toList()) else parts.groupBy { ai.effectiveModel(it.task) }
                    for ((m, group) in byModel) {
                        val t0 = group.first().task
                        val sys = system(group.toSet())
                        if (intel.pov != "first" && TextFacts.firstPersonShare(text) >= FIRST_PERSON) lock.withLock { intel.pov = "first" }
                        val user = series + prompt(intel, u, text.take(ai.budgetWith(m)), group.toSet(), author)
                        val reply = patiently(id, done, todo.size) { ai.completeWith(m, t0, sys, user, maxOut = 1800) }
                        lock.withLock { intel.spent += cost(m, sys.length + user.length, reply.length); intel.model = ai.nameOf(m) }
                        val json = parseJson(reply) ?: continue
                        lock.withLock { merge(intel, u.index, json, text, group.toSet(), author) }
                    }
                    lock.withLock { u.doneTo = to; IntelTidy.tidy(intel, bookTitle, author) }
                    save(intel)
                    done++
                    // every few parts the AI tidies up what it found: same people, same places, nameless folk
                    if (done % 3 == 0 || done == todo.size) {
                        runCatching { cleanup(id, intel, override, bookTitle, author) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                        runCatching { quality(intel, book, override, bookTitle, author) }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                    }
                    _progress.update { it + (id to IntelProgress(true, done, todo.size)) }
                }
                _progress.update { it + (id to IntelProgress(false, done, todo.size)) }
            } catch (e: kotlinx.coroutines.CancellationException) {
                _progress.update { it - id }
                throw e
            } catch (e: Throwable) {
                _progress.update { it + (id to IntelProgress(false, 0, 0, e.message ?: "Ошибка ИИ")) }
            }
        }.also { job ->
            // a finished job leaves the map, so it isn't kept for the life of the app
            job.invokeOnCompletion { jobs.remove(id, job) }
            job.start()
        }
    }

    /** Dollars for one request on [m] (0 on the phone); characters ≈ 3.2 per token for Russian. */
    private fun cost(m: ModelRef, inChars: Int, outChars: Int): Double {
        if (m.isLocal) return 0.0
        val id = if (m.isAuto) Ai.get(ctx).settings.api.let { if (it.ready) it.model else return 0.0 } else m.id.substringAfter(':')
        val (i, o) = price(id)
        return inChars / 3.2 / 1e6 * i + outChars / 3.2 / 1e6 * o
    }

    /**
     * Checks what was found against the text itself and fills the gaps in one small request:
     * frequent names with no card, main people with no ties though they're often together, empty descriptions,
     * and groups by meaning for a book without families. Mentions are recounted from the text.
     */
    private suspend fun quality(intel: Intel, book: ParsedBook, override: ModelRef?, bookTitle: String, author: String) {
        val upTo = intel.readTo.coerceAtMost(book.blocks.size); if (upTo <= 0) return
        val paras = (0 until upTo).map { book.blocks[it].text }
        val text = paras.joinToString("\n")
        val idx = TextFacts.Index(text)
        // the text work is slow on a long book, so it runs outside the lock (screens and the reader wait on it)
        val nameSets = lock.withLock {
            intel.people.values.associate { p -> p.name to (listOf(p.name) + p.aliases.filter { a -> a.firstOrNull()?.isUpperCase() == true && !IntelRules.looksNameless(a) }).distinct() }
        }
        // honest counts: whole words, every case form, a mention of the full name counted once
        val counts = nameSets.mapValues { (_, names) -> names.flatMap { TextFacts.positions(idx, it) }.toSet().size }
        val cands = TextFacts.candidates(idx, 4)
        // a book told by «я»: found in what was read, and the cards of «я», «главный герой» and the like become one
        val firstShare = TextFacts.firstPersonShare(text)
        lock.withLock {
            if (intel.pov != "first" && firstShare >= FIRST_PERSON) intel.pov = "first"
            if (intel.pov == "first") {
                if (intel.narrator.isBlank()) intel.narrator = NARRATOR
                val alike = intel.people.keys.filter { it != intel.narrator && isNarratorWord(it) }
                if (intel.narrator !in intel.people) {
                    val from = alike.firstOrNull()
                    if (from != null) IntelTidy.rename(intel, from, intel.narrator)
                    else intel.people[intel.narrator] = IPerson(intel.narrator, "", "Рассказывает историю от первого лица", mutableSetOf("я"), 0, 0, mutableSetOf(0), "")
                }
                intel.people.keys.filter { it != intel.narrator && isNarratorWord(it) }.forEach { IntelTidy.mergePeople(intel, it, intel.narrator) }
            }
        }
        lock.withLock {
            counts.forEach { (n, c) -> if (c > 0) intel.people[n]?.mentions = c }
            if (intel.pov == "first") intel.people[intel.narrator]?.let { it.mentions = maxOf(it.mentions, TextFacts.firstPersonCount(text)); it.minor = false; it.cameo = false }
            val top = intel.people.values.maxOfOrNull { it.mentions } ?: 0
            intel.people.values.forEach { p -> if (!TextFacts.minorByCounts(p.mentions, p.units.size, top)) p.minor = false }
        }
        val stemOf = lock.withLock { intel.people.values.sortedByDescending { it.mentions }.take(14).associate { it.name to (TextFacts.nameStems(it.name).lastOrNull() ?: "") } }
        val pairs = TextFacts.together(paras, stemOf.values.filter { it.isNotBlank() })
        class Gap(val missing: List<TextFacts.Candidate>, val lonely: List<Pair<String, String>>, val weak: List<String>, val groups: Boolean, val cameos: Boolean, val narrator: Boolean = false)
        val gap = lock.withLock {
            val known = intel.people.values.flatMap { p -> (listOf(p.name) + p.aliases).flatMap { TextFacts.nameStems(it) } }.toSet()
            val topC = cands.firstOrNull()?.count ?: 0
            val missing = cands.filter { c ->
                c.count >= maxOf(6, topC / 15) && c.stem !in known && c.form !in intel.checked &&
                    intel.notPeople.none { TextFacts.stem(it) == c.stem } && intel.places.keys.none { TextFacts.nameStems(it).contains(c.stem) }
            }.take(8)
            val main = stemOf.keys.mapNotNull { intel.people[it] }
            val tied = intel.rels.flatMap { listOf(it.a, it.b) }.toSet()
            val lonely = main.filter { it.name !in tied }.mapNotNull { p ->
                val s = stemOf[p.name]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val best = pairs.entries.filter { (k, v) -> v >= 3 && (k.first == s || k.second == s) }.maxByOrNull { it.value } ?: return@mapNotNull null
                val other = if (best.key.first == s) best.key.second else best.key.first
                val o = stemOf.entries.firstOrNull { it.value == other }?.key ?: return@mapNotNull null
                p.name to o
            }.take(6)
            val weak = main.filter { TextFacts.weakAbout(it.about) }.map { it.name }.take(8)
            // only real families count: a label the AI made up for unrelated people is not one
            val fam = intel.people.values.filter { it.group.isNotBlank() }.groupBy { it.group }.count { (g, m) -> m.size >= 2 && IntelRules.isRealFamily(g, m, intel.rels) }
            val groups = !intel.groupsMode && intel.people.size >= 6 && fam < 2
            Gap(missing, lonely, weak, groups, intel.qualityVersion < QUALITY_VERSION && intel.people.size >= 4, intel.pov == "first" && intel.narrator == NARRATOR && intel.qualityVersion < QUALITY_VERSION)
        }
        if (gap.missing.isEmpty() && gap.lonely.isEmpty() && gap.weak.isEmpty() && !gap.groups && !gap.cameos && !gap.narrator) { lock.withLock { intel.qualityVersion = QUALITY_VERSION }; save(intel); return }
        fun around(name: String, n: Int): String = TextFacts.positions(idx, name).take(n)
            .joinToString(" … ") { k -> text.substring(maxOf(0, k - 140), minOf(text.length, k + 160)).replace('\n', ' ') }
        val known = lock.withLock { intel.people.values.sortedByDescending { it.mentions }.take(40).joinToString("; ") { it.name } }
        val groupList = if (gap.groups) lock.withLock { intel.people.values.sortedByDescending { it.mentions }.take(40).joinToString("; ") { "${it.name} — ${it.about.take(60)}" } } else ""
        val user = buildString {
            append("Книга: «").append(bookTitle).append("», автор ").append(author).append(".\n")
            append("Известные персонажи: ").append(known).append("\n")
            if (gap.missing.isNotEmpty()) {
                append("\nЧАСТЫЕ ИМЕНА БЕЗ КАРТОЧКИ — кто это? (люди → people, не люди → not)\n")
                gap.missing.forEach { c -> append("• ").append(c.form).append(" ×").append(c.count).append(": ").append(around(c.form, 2).take(600)).append("\n") }
            }
            if (gap.lonely.isNotEmpty()) {
                append("\nКЕМ ПРИХОДЯТСЯ ДРУГ ДРУГУ (они часто рядом) → rels\n")
                gap.lonely.forEach { (a, b) ->
                    val pa = paras.firstOrNull { p -> TextFacts.count(p, a) > 0 && TextFacts.count(p, b) > 0 }.orEmpty().take(500)
                    append("• ").append(a).append(" — ").append(b).append(": ").append(pa).append("\n")
                }
            }
            if (gap.weak.isNotEmpty()) {
                append("\nНЕТ ОПИСАНИЯ → about (кто это для сюжета, 6–15 слов, без слова «персонаж»)\n")
                gap.weak.forEach { n -> append("• ").append(n).append(": ").append(around(n, 1).take(320)).append("\n") }
            }
            if (gap.cameos) {
                append("\nКТО ИЗ НИХ ЛИШЬ УПОМИНАЕТСЯ — реальные исторические лица, знаменитости, писатели, философы, боги, на кого ссылаются, но кто сам не действует в сюжете книги → mentioned\n")
                append(lock.withLock { intel.people.values.sortedByDescending { it.mentions }.take(50).joinToString("; ") { "${it.name} — ${it.about.take(50)}" } }).append("\n")
            }
            if (gap.narrator) {
                append("\nКНИГА ОТ ПЕРВОГО ЛИЦА. «Я» — рассказчик, его карточка «$NARRATOR». Если в отрывках его называют по имени (обращаются к нему, он представляется) → \"narrator\":\"Имя\". ")
                append("Кто из известных персонажей на самом деле и есть рассказчик (то же лицо под другим словом: «главный герой», «я») → \"narrator_same\":[\"имя\"].\n")
                append(lock.withLock { TextFacts.firstPersonLines(text, 6) }).append("\n")
            }
            if (gap.groups) append("\nСЕМЕЙ В КНИГЕ НЕТ — разложи людей на 3–6 групп по смыслу (например «Главный герой и близкие», «Исторические лица», «Собеседники», «Учёные») → groups\n").append(groupList).append("\n")
        }
        val ai = Ai.get(ctx)
        val m = override ?: ai.effectiveModel(AiTask.MAP)
        val reply = ai.completeWith(m, AiTask.MAP, QUALITY, user, maxOut = 1200)
        val o = parseJson(reply)
        fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        fun JSONArray?.strs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        lock.withLock {
            intel.spent += cost(m, QUALITY.length + user.length, reply.length)
            gap.missing.forEach { intel.checked += it.form }
            if (o != null) {
                o.optJSONArray("people").objs().forEach { p ->
                    val name = canonical(intel, p.optString("n"))
                    if (name.length < 2 || name in intel.notPeople || IntelRules.isAuthor(name, author) || intel.people.containsKey(name)) return@forEach
                    val units = intel.units.filter { u -> u.doneTo > u.start && (u.start until minOf(u.doneTo, upTo)).any { b -> TextFacts.count(book.blocks[b].text, name) > 0 } }.map { it.index }.toMutableSet()
                    val first = units.minOrNull() ?: 0
                    intel.people[name] = IPerson(name, IntelRules.matchFamily(IntelRules.cleanGroup(p.optString("g")), intel.families), TextFacts.cleanAbout(p.optString("a")),
                        p.optJSONArray("al").strs().toMutableSet(), first, TextFacts.positions(idx, name).size, units.ifEmpty { mutableSetOf(first) }, "",
                        sex = p.optString("sx").lowercase().takeIf { it == "m" || it == "f" } ?: "")
                }
                o.optJSONArray("not").strs().forEach { intel.checked += it }
                if (intel.pov == "first") {
                    o.optJSONArray("narrator_same").strs().forEach { n -> intel.person(n)?.takeIf { it.name != intel.narrator }?.let { IntelTidy.mergePeople(intel, it.name, intel.narrator) } }
                    val heard = o.optString("narrator").trim()
                    if (heard.length >= 2 && intel.narrator == NARRATOR && !isNarratorWord(heard) && !IntelRules.looksNameless(heard) && !IntelRules.isAuthor(heard, author)) {
                        val to = canonical(intel, heard)
                        // the part where the name is first heard in the text
                        val at = intel.units.firstOrNull { u -> u.doneTo > u.start && (u.start until minOf(u.doneTo, upTo)).any { b -> TextFacts.count(book.blocks[b].text, heard) > 0 } }?.index ?: 0
                        if (to in intel.people && to != NARRATOR) IntelTidy.mergePeople(intel, NARRATOR, to) else IntelTidy.rename(intel, NARRATOR, to)
                        intel.people[to]?.aliases?.add(NARRATOR)
                        intel.narrator = to; intel.narratorNamedAt = at
                    }
                }
                o.optJSONArray("mentioned").strs().forEach { n -> intel.person(n)?.let { p -> p.cameo = true; p.minor = true } }
                o.optJSONArray("rels").objs().forEach { r ->
                    val a = intel.people[canonical(intel, r.optString("a"))]; val b = intel.people[canonical(intel, r.optString("b"))]
                    addRel(intel, maxOf(a?.first ?: 0, b?.first ?: 0), r)
                }
                o.optJSONObject("about")?.let { ab -> ab.keys().forEach { n -> intel.person(n)?.let { p -> TextFacts.cleanAbout(ab.optString(n)).takeIf { !TextFacts.weakAbout(it) }?.let { p.about = it } } } }
                o.optJSONObject("groups")?.let { gr ->
                    val names = ArrayList<String>()
                    gr.keys().forEach { n -> intel.person(n)?.let { p -> IntelRules.cap(gr.optString(n)).takeIf { it.length > 1 }?.let { g -> p.group = g; if (g !in names) names += g } } }
                    if (names.size >= 2) { intel.groupsMode = true; intel.families.clear(); intel.families += names }
                }
                IntelTidy.tidy(intel, bookTitle, author)
            }
            intel.qualityVersion = QUALITY_VERSION
        }
        save(intel)
    }

    private val repairTried = java.util.Collections.synchronizedSet(HashSet<String>())

    /**
     * A book the AI read with an older app gets the newer check once (families, people only mentioned, gaps):
     * one small request, in the background, when its screens are opened.
     */
    private fun repairIfOld(id: String, live: Intel) {
        if (live.isEmpty || live.qualityVersion >= QUALITY_VERSION || jobs[id]?.isActive == true || !repairTried.add(id)) return
        scope.launch {
            runCatching {
                val book = Library.get(ctx).open(id)
                val (t, a) = meta(id)
                quality(live, book, bookModel(id)?.let { Ai.get(ctx).resolve(it) }, t, a)
            }.onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
        }
    }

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
        val askSetting = lock.withLock { intel.setting.isBlank() }
        val user = "Книга: «$bookTitle», автор $author.\nПЕРСОНАЖИ (имя | семья | кто | упоминаний):\n$people\n\nМЕСТА: $places\n\nСОБЫТИЯ (id | часть | событие):\n$events" +
            if (askSetting) "\n\nТакже укажи \"setting\": где и когда идёт действие — одно из: ancient | medieval | renaissance | victorian | modern | east | fantasy | space | postapoc." else ""
        val reply = ai.completeWith(m, AiTask.MAP, CLEANUP, user, maxOut = 900)
        lock.withLock { intel.spent += cost(m, CLEANUP.length + user.length, reply.length) }
        val o = parseJson(reply) ?: return
        fun JSONArray?.pairsOf() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONArray(it)?.takeIf { a -> a.length() >= 2 }?.let { a -> a.optString(0) to a.optString(1) } }
        fun JSONArray?.strs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        lock.withLock {
            o.optString("setting").trim().lowercase().takeIf { it in SETTINGS }?.let { intel.setting = it }
            // same person: keep the proper name, the descriptive one becomes an alias
            o.optJSONArray("same").pairsOf().forEach { (x, y) ->
                val a = intel.person(x)?.name ?: return@forEach; val b = intel.person(y)?.name ?: return@forEach
                if (a == b) return@forEach
                val pa = intel.people[a] ?: return@forEach; val pb = intel.people[b] ?: return@forEach
                val keepB = IntelRules.looksNameless(a) && !IntelRules.looksNameless(b) || (IntelRules.looksNameless(a) == IntelRules.looksNameless(b) && pb.mentions >= pa.mentions)
                if (keepB) IntelTidy.mergePeople(intel, a, b) else IntelTidy.mergePeople(intel, b, a)
            }
            o.optJSONArray("not_people").strs().forEach { n -> intel.person(n)?.takeIf { it.name.equals(n, true) && it.name != intel.narrator }?.let { IntelTidy.notAPerson(intel, it.name) } }
            val top = intel.people.values.maxOfOrNull { it.mentions } ?: 0
            // the AI may call someone «passing» — the text decides: many mentions in many parts is never episodic
            o.optJSONArray("minor").strs().forEach { n -> intel.people[n]?.let { p -> if (TextFacts.minorByCounts(p.mentions, p.units.size, top)) p.minor = true } }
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
                    _progress.update { it + (id to IntelProgress(true, done, total, paused = "Пауза: модель работает, только когда приложение открыто. Продолжу, когда вернёшься.")) }
                    while (!withContext(Dispatchers.Main) { foreground() }) kotlinx.coroutines.delay(1500)
                    _progress.update { it + (id to IntelProgress(true, done, total)) }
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
        if (i.pov == "first") append(narratorNote(i)).append(if (IntelPart.RECAP in parts) "В пересказах называй его «рассказчик» (или по имени, если оно известно), не «главный герой» и не «автор».\n" else "")
        if (IntelPart.PEOPLE in parts && i.families.isNotEmpty()) append("Семьи и стороны книги (поле g выбирай из них; новую добавляй, только если это действительно новая семья или сторона): ").append(i.families.joinToString("; ")).append("\n")
        if (i.notPeople.isNotEmpty()) append("НЕ персонажи, не добавляй: ").append(i.notPeople.take(40).joinToString("; ")).append("\n")
        if (i.samePeople.isNotEmpty()) append("Одни и те же люди: ").append(i.samePeople.entries.take(40).joinToString("; ") { "${it.key} = ${it.value}" }).append("\n")
        if (IntelPart.PLACES in parts && i.notPlaces.isNotEmpty()) append("НЕ места, не добавляй: ").append(i.notPlaces.take(40).joinToString("; ")).append("\n")
        val known = i.people.values.sortedByDescending { it.mentions }.take(50).sortedWith(compareBy({ it.first }, { it.name }))
        if (known.isNotEmpty()) append("Уже известные персонажи (пиши имена ровно так): ").append(known.joinToString("; ") { it.name + if (it.aliases.isEmpty()) "" else " (" + it.aliases.take(3).joinToString(", ") + ")" }).append("\n")
        if (IntelPart.ENTRIES in parts && i.entries.isNotEmpty()) append("Уже в справочнике: ").append(i.entries.keys.take(60).joinToString("; ")).append("\n")
        if (IntelPart.THEMES in parts && i.themes.isNotEmpty()) append("Известные темы и образы: ").append(i.themes.keys.joinToString("; ")).append("\n")
        if (IntelPart.PLACES in parts && i.places.isNotEmpty()) append("Известные места: ").append(i.places.keys.take(40).joinToString("; ")).append("\n")
        if (IntelPart.PEOPLE in parts) {
            // facts from the text itself: who is named most, and who appears next to whom
            val cands = TextFacts.candidates(text, 2).take(18)
            if (cands.isNotEmpty()) append("Чаще всего в этой части с большой буквы (имена людей среди них — обязательно в people): ").append(cands.joinToString("; ") { "${it.form} ×${it.count}" }).append("\n")
            val byStem = cands.associate { it.stem to it.form }
            val pairs = TextFacts.together(text.split('\n'), byStem.keys).entries.filter { it.value >= 2 }.sortedByDescending { it.value }.take(10)
            if (pairs.isNotEmpty()) append("Часто вместе в одном абзаце (проверь, кем они друг другу приходятся, и дай связи в rels): ").append(pairs.joinToString("; ") { "${byStem[it.key.first]} + ${byStem[it.key.second]} ×${it.value}" }).append("\n")
        }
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
        if (i.pov == "first" && i.narrator.isNotBlank() && isNarratorWord(n)) return i.narrator
        i.people[n]?.let { return it.name }
        i.people.values.firstOrNull { p -> p.aliases.any { it.equals(n, true) } }?.let { return it.name }
        val words = n.lowercase().split(' ').filter { it.length > 2 }.toSet()
        val hits = i.people.values.filter { p -> val pw = p.name.lowercase().split(' ').toSet(); words.isNotEmpty() && (pw.containsAll(words) || words.containsAll(pw)) }
        return if (hits.size == 1) hits[0].name.also { if (!it.equals(n, true)) hits[0].aliases += n } else n
    }

    /** One tie from the AI, checked: both people known, a real tie, not a repeat of one already there. */
    private fun addRel(i: Intel, unit: Int, r: JSONObject) {
        val a = canonical(i, r.optString("a")); val b = canonical(i, r.optString("b"))
        if (a == b || a !in i.people || b !in i.people) return
        val label = r.optString("l").trim()
        val kind = r.optString("k").lowercase().takeIf { it in IntelRules.KINDS } ?: IntelRules.kindFromLabel(label, r.optString("t"))
        if (kind == "other" && (label.isBlank() || !IntelRules.isTie(label))) return
        val type = IntelRules.styleOf(kind)
        val old = i.rels.filter { (it.a == a && it.b == b || it.a == b && it.b == a) && it.until == null }
        // the same tie seen from either side is one tie
        if (old.any { it.kind == kind && it.a == a || it.kind == IntelRules.inverse(kind) && it.a == b }) return
        if (old.any { it.mine && it.type == type }) return
        // a changed relation ends the old one here (невеста → жена, друг → враг)
        old.filter { !it.mine && (it.type == type || setOf(it.type, type) == setOf("friend", "enemy") || setOf(it.type, type) == setOf("love", "enemy")) }.forEach { it.until = unit }
        i.rels += IRel(a, b, label, type, unit, kind = kind)
    }

    private fun merge(i: Intel, unit: Int, o: JSONObject, text: String, parts: Set<IntelPart>, author: String) {
        fun JSONArray?.objs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        fun JSONArray?.strs() = if (this == null) emptyList() else (0 until length()).mapNotNull { optString(it).takeIf { s -> s.isNotBlank() } }
        if (IntelPart.PEOPLE in parts && i.pov == "first") {
            // the narrator: one card, and its name once the book says it
            if (i.narrator.isBlank()) i.narrator = NARRATOR
            if (i.narrator !in i.people) i.people[i.narrator] = IPerson(i.narrator, "", "Рассказывает историю от первого лица", mutableSetOf("я"), unit, 0, mutableSetOf(unit), "")
            val heard = o.optString("narrator").trim().trim('«', '»', '"')
            if (heard.length >= 2 && i.narrator == NARRATOR && !isNarratorWord(heard) && !IntelRules.isAuthor(heard, author) && !IntelRules.looksNameless(heard)) {
                val to = canonical(i, heard)
                if (to in i.people && to != NARRATOR) IntelTidy.mergePeople(i, NARRATOR, to) else IntelTidy.rename(i, NARRATOR, to)
                i.people[to]?.aliases?.add(NARRATOR)
                i.narrator = to; i.narratorNamedAt = unit
            }
            i.people[i.narrator]?.let { n -> n.units += unit; n.mentions += TextFacts.firstPersonCount(text); n.minor = false; n.cameo = false }
        }
        if (IntelPart.PEOPLE in parts) {
            o.optJSONArray("people").objs().forEach { p ->
                val name = canonical(i, p.optString("n")); if (name.length < 2) return@forEach
                if (name == i.narrator && i.pov == "first") { i.people[name]?.let { n -> TextFacts.cleanAbout(p.optString("a")).takeIf { !TextFacts.weakAbout(it) }?.let { n.about = it }; if (n.sex.isBlank()) n.sex = p.optString("sx").lowercase().takeIf { it == "m" || it == "f" } ?: "" }; return@forEach }
                if (name in i.notPeople || IntelRules.isAuthor(name, author)) return@forEach
                val have = i.people[name]
                val m = TextFacts.count(text, name)
                val g = IntelRules.matchFamily(IntelRules.cleanGroup(p.optString("g")), i.families)
                val sex = p.optString("sx").lowercase().takeIf { it == "m" || it == "f" } ?: ""
                val about = TextFacts.cleanAbout(p.optString("a"))
                if (have == null) i.people[name] = IPerson(name, g, about, p.optJSONArray("al").strs().toMutableSet(), unit, m, mutableSetOf(unit), p.optString("sc"), sex = sex)
                else {
                    have.units += unit; have.mentions += m
                    if (have.group.isBlank()) have.group = g
                    if (have.sex.isBlank()) have.sex = sex
                    if (TextFacts.weakAbout(have.about) && !TextFacts.weakAbout(about) || about.length > have.about.length && have.about.length < 40) have.about = about
                    have.aliases += p.optJSONArray("al").strs().filter { !it.equals(name, true) }
                }
            }
            o.optJSONArray("rels").objs().forEach { r -> addRel(i, unit, r) }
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
        private const val SCHEMA_PEOPLE = "\"people\": [{\"n\":\"Полное имя, как в книге\",\"sx\":\"m|f\",\"g\":\"ФАМИЛИЯ рода или сторона: «Аудиторе», «Пацци», «шайка Вьери», «Медичи». НЕ роль: не «друг», «слуга», «доктор», «семья»; если ни к кому не относится — пусто\",\"a\":\"кто это для сюжета, 6–15 слов, без слова «персонаж» («Старший брат Эцио, весельчак и задира»)\",\"al\":[\"другие имена и прозвища, в т.ч. «мать Эцио»\"],\"sc\":\"если появляется впервые — сцена появления одной фразой\"}]. Только люди с именем, которые действуют; безымянных («незнакомец», «стражник») и автора книги не добавляй,\n" +
            "\"rels\": [{\"a\":\"Имя\",\"b\":\"Имя\",\"k\":\"кем b приходится a: parent|child|sibling|spouse|betrothed|love|relative|friend|ally|mentor|student|master|servant|colleague|rival|enemy|other\",\"l\":\"только для other: 1–3 слова\"}]. Пример: отец Эцио — Джованни → {\"a\":\"Эцио Аудиторе\",\"b\":\"Джованни Аудиторе\",\"k\":\"parent\"}. «Упоминает», «говорит о» — не связь,\n"
        private const val SCHEMA_EVENTS = "\"events\": [{\"t\":\"событие, до 8 слов\",\"d\":\"1–2 предложения\",\"k\":\"meet (первая встреча двух и более людей) | love | family | battle | death | conflict | turn (открытие, решение, перемена, всё остальное)\",\"i\":1-3 (важность),\"p\":[\"участники\"],\"date\":\"когда в мире книги, только если ясно из текста, иначе пусто\",\"y\":год числом или null}]. Каждое событие один раз, без пересказа одного и того же разными словами,\n"
        private const val SCHEMA_PLACES = "\"places\": [{\"n\":\"место с собственным названием («палаццо Веккьо», «река Арно»); не общие слова вроде «сад», «улица», «башня»\",\"a\":\"что это, одна фраза\",\"p\":[\"кто там бывает в этом куске\"]}],\n"
        private const val SCHEMA_ENTRIES = "\"glossary\": [{\"n\":\"понятие, предмет, организация, существо, место или трудное слово (не люди)\",\"s\":\"place|idea|thing|org|beast|word\",\"a\":\"определение одной-двумя фразами\",\"al\":[\"другие названия\"],\"r\":[\"связанные понятия\"],\"p\":[\"связанные персонажи\"]}],\n"
        private const val SCHEMA_THEMES = "\"themes\": [{\"n\":\"тема или повторяющийся образ (1–3 слова)\",\"k\":\"theme — идея (месть, власть, семья) | motif — повторяющийся предмет или образ (кольцо, птица, огонь)\",\"w\":1-3 насколько важна в этом куске (1 мельком, 2 заметна, 3 важна),\"d\":\"что это в книге, одна фраза\",\"x\":\"конкретная сцена этого куска, где тема проявляется, одна фраза (не «упоминается в тексте»)\",\"p\":[\"связанные персонажи\"]}],\n"
        private const val SCHEMA_RECAP = "\"recap\": {\"line\":\"суть куска одной фразой\",\"kid\":\"то же простыми словами для ребёнка\",\"d\":\"пересказ 3–5 предложений\",\"who\":[\"кто впервые появился\"],\"ch\":[\"что изменилось, коротко\"],\"open\":\"открытый вопрос, который оставляет кусок\",\"key\":\"ключевой момент, до 8 слов\",\"quote\":\"одна короткая дословная цитата из текста\",\"q\":{\"q\":\"вопрос на понимание\",\"o\":[\"верный ответ\",\"неверный\",\"неверный\"]}}\n"

        /** Bump when the quality check learns something new: books read before get it once. */
        private const val QUALITY_VERSION = 3
        /** Share of «я / меня / мой» among the personal pronouns of the narration that makes a book first-person. */
        private const val FIRST_PERSON = .3f
        private val NARRATOR_WORDS = setOf("я", "рассказчик", "рассказчица", "главный герой", "главная героиня", "протагонист", "герой-рассказчик", "повествователь", "автор-рассказчик", "безымянный рассказчик", "narrator", "i", "me")
        fun isNarratorWord(s: String) = s.trim().lowercase().trim('«', '»', '"', '.').let { it in NARRATOR_WORDS || it.startsWith("рассказчик") }

        /** What the AI is told about a book told by «я». */
        fun narratorNote(i: Intel): String = buildString {
            append("ПОВЕСТВОВАНИЕ ОТ ПЕРВОГО ЛИЦА. «Я» в тексте — рассказчик, персонаж книги (не автор книги). ")
            if (i.narrator.isBlank() || i.narrator == NARRATOR) append("Его имя пока не названо: в people, rels и events он «$NARRATOR» (ровно так). «Я», «главный герой», «протагонист» — это он; связи вида «мой брат» записывай как связь «$NARRATOR» с этим человеком. Если в этом куске прозвучало его имя (к нему обратились, он представился), добавь ключ \"narrator\":\"Имя\". ")
            else append("Рассказчик — «${i.narrator}» (пиши так); «я» в тексте — это он. ")
            append("Если в разных главах рассказывают разные люди, «я» — тот, кто рассказывает в этом куске.\n")
        }
        private const val QUALITY = "Ты проверяешь данные о персонажах книги по отрывкам текста. Отвечай ТОЛЬКО одним JSON-объектом без markdown. Ключи:\n" +
            "\"people\": [{\"n\":\"полное имя\",\"sx\":\"m|f\",\"g\":\"семья или сторона, если есть\",\"a\":\"кто это для сюжета, 6–15 слов, без слова «персонаж»\",\"al\":[\"другие имена\"]}] — только люди (и разумные существа) из списка частых имён,\n" +
            "\"not\": [\"слово\"] — частые имена, которые не люди (места, названия, предметы),\n" +
            "\"rels\": [{\"a\":\"Имя\",\"b\":\"Имя\",\"k\":\"кем b приходится a: parent|child|sibling|spouse|betrothed|love|relative|friend|ally|mentor|student|master|servant|colleague|rival|enemy|other\",\"l\":\"только для other: 1–3 слова\"}],\n" +
            "\"about\": {\"имя\":\"кто это для сюжета\"},\n" +
            "\"groups\": {\"имя\":\"группа по смыслу\"} — только если просят,\n" +
            "\"mentioned\": [\"имя\"] — только если просят: кто лишь упоминается и не действует в сюжете.\n" +
            "Опирайся только на отрывки и список. Чего не видно — не пиши."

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

        val SETTINGS = setOf("ancient", "medieval", "renaissance", "victorian", "modern", "east", "fantasy", "space", "postapoc")

        @Volatile private var instance: IntelRepo? = null
        fun get(ctx: Context): IntelRepo = instance ?: synchronized(this) { instance ?: IntelRepo(ctx.applicationContext).also { instance = it } }
    }
}
