package io.github.galis228.materialereader.ai

import io.github.galis228.materialereader.ai.IntelRules.cap
import io.github.galis228.materialereader.ai.IntelRules.cleanDate
import io.github.galis228.materialereader.ai.IntelRules.cleanGroup

/**
 * Edits on [Intel] that keep it consistent: merging two people or places into one (everywhere they're mentioned),
 * and a local clean-up of what the AI wrote. No AI here; all of it is cheap and safe to run after every part.
 */
object IntelTidy {

    /** «мать Эцио» is «Мария Аудиторе»: [from] disappears, everything about it moves to [into]. */
    fun mergePeople(i: Intel, from: String, into: String) {
        if (from == into) return
        val a = i.people[from] ?: return
        val b = i.people[into] ?: return
        b.aliases += a.aliases + from; b.aliases.remove(into)
        b.mentions += a.mentions; b.units += a.units; b.first = minOf(a.first, b.first)
        if (b.group.isBlank()) b.group = a.group
        if (b.sex.isBlank()) b.sex = a.sex
        if (b.about.length < 20 && a.about.length > b.about.length) b.about = a.about
        if (b.scene.isBlank()) b.scene = a.scene
        if (b.note.isBlank()) b.note = a.note else if (a.note.isNotBlank()) b.note += "\n" + a.note
        b.minor = b.minor && a.minor
        i.people.remove(from)
        rename(i, from, into)
        i.samePeople[from] = into
        i.samePeople.entries.filter { it.value == from }.forEach { it.setValue(into) }
    }

    /** Renames a person everywhere (also used after a merge). */
    fun rename(i: Intel, from: String, to: String) {
        i.people.remove(from)?.let { p ->
            val np = IPerson(to, p.group, p.about, (p.aliases + from).filter { it != to }.toMutableSet(), p.first, p.mentions, p.units, p.scene, p.note, p.sex, p.minor)
            i.people[to] = np
        }
        i.rels.forEach { r -> if (r.a == from) r.a = to; if (r.b == from) r.b = to }
        i.rels.removeAll { it.a == it.b }
        i.events.forEachIndexed { k, e -> if (from in e.people) i.events[k] = copy(e, people = e.people.map { if (it == from) to else it }.distinct()) }
        i.places.values.forEach { if (it.people.remove(from)) it.people += to }
        i.entries.values.forEach { if (it.people.remove(from)) it.people += to }
        i.themes.values.forEach { if (it.people.remove(from)) it.people += to }
        i.recaps.values.toList().forEach { r -> if (from in r.who) i.recaps[r.unit] = IRecap(r.unit, r.line, r.kid, r.details, r.who.map { if (it == from) to else it }.distinct(), r.changes, r.open, r.moment, r.quote, r.quiz, r.updatedAt) }
        dedupeRels(i)
    }

    /** «Не персонаж»: gone from people and ties, and never added again. */
    fun notAPerson(i: Intel, name: String) {
        i.people.remove(name)
        i.rels.removeAll { it.a == name || it.b == name }
        i.events.forEachIndexed { k, e -> if (name in e.people) i.events[k] = copy(e, people = e.people - name) }
        i.notPeople += name
    }

    fun mergePlaces(i: Intel, from: String, into: String) {
        if (from == into) return
        val a = i.places.remove(from) ?: return
        val b = i.places[into] ?: run { i.places[from] = a; return }
        b.units += a.units; b.people += a.people; b.aliases += a.aliases + from
        if (b.about.length < 20 && a.about.length > b.about.length) b.about = a.about
        i.samePlaces[from] = into
    }

    fun notAPlace(i: Intel, name: String) { i.places.remove(name); i.notPlaces += name }

    private fun copy(e: IEvent, people: List<String> = e.people) =
        IEvent(e.id, e.unit, e.title, e.text, e.type, e.imp, people, e.date, e.year, e.mine, e.pinned, e.gone)

    /** One tie per pair and kind; reader's own ties win; non-ties («упоминает») dropped. */
    fun dedupeRels(i: Intel) {
        i.rels.forEach { r -> if (r.kind.isBlank()) r.kind = IntelRules.kindFromLabel(r.label, r.type); r.type = IntelRules.styleOf(r.kind) }
        i.rels.removeAll { !it.mine && it.kind == "other" && !IntelRules.isTie(it.label) }
        // a pair with a real tie doesn't also need a vague one («вопрос о связи» next to «друг»)
        val realPairs = i.rels.filter { it.kind != "other" && it.until == null }.map { listOf(it.a, it.b).sorted() }.toSet()
        i.rels.removeAll { !it.mine && it.kind == "other" && listOf(it.a, it.b).sorted() in realPairs }
        val seen = HashMap<String, IRel>()
        val drop = HashSet<IRel>()
        // newest first, so a later, more precise tie wins over an older one of the same style
        for (r in i.rels.sortedWith(compareByDescending<IRel> { it.mine }.thenByDescending { it.from })) {
            if (r.until != null) continue
            val pair = listOf(r.a, r.b).sorted().joinToString("|")
            val key = pair + "|" + r.type
            val have = seen[key]
            if (have == null) seen[key] = r else drop += r
        }
        i.rels.removeAll(drop)
    }

    /**
     * Local clean-up, run after every part and when old data is loaded:
     * the author out of the characters, families instead of roles, nameless folk folded away,
     * generic places out and same places together, duplicate events merged, «null» dates gone,
     * capital letters, themes vs motifs, readable part titles.
     */
    fun tidy(i: Intel, bookTitle: String, author: String) {
        // parts
        i.units.forEachIndexed { n, u -> if (!u.renamed) u.title = IntelRules.chapterTitle(u.title, n + 1, bookTitle, author) }
        // people
        i.people.keys.filter { IntelRules.isAuthor(it, author) || it in i.notPeople }.forEach { notAPerson(i, it) }
        i.people.values.forEach { p ->
            p.group = cleanGroup(p.group)
            if (p.sex.isBlank()) p.sex = IntelRules.guessSex(p.name)
            p.about = cap(p.about)
        }
        // families: the book's list from groups that more than a passing figure has;
        // the same family spelled two ways («Голгофский» / «Голгоский») becomes one — the more common spelling wins
        val groups = i.people.values.filter { it.group.isNotBlank() }.groupingBy { it.group }.eachCount()
        groups.entries.sortedByDescending { it.value }.forEach { (g, _) ->
            if (i.families.none { it.equals(g, true) } && IntelRules.matchFamily(g, i.families) == g) i.families += g
        }
        i.families.toList().forEach { f -> val other = i.families.firstOrNull { it != f && IntelRules.matchFamily(f, listOf(it)) == it }; if (other != null && groups[f] ?: 0 <= groups[other] ?: 0) i.families.remove(f) }
        i.people.values.forEach { p ->
            p.group = IntelRules.matchFamily(p.group, i.families)
            if (p.group.isBlank()) p.group = IntelRules.familyBySurname(p.name, i.families)
        }
        val top = i.people.values.maxOfOrNull { it.mentions } ?: 0
        i.people.values.forEach { p -> if (IntelRules.looksNameless(p.name) && p.mentions <= maxOf(3, top / 20)) p.minor = true }
        i.people.values.forEach { p -> if (p.cameo) p.minor = true }
        dedupeRels(i)
        // a «family» whose name is in no one's name and whose people aren't kin is a label the AI made up: not a family
        if (!i.groupsMode) i.people.values.filter { it.group.isNotBlank() }.groupBy { it.group }.forEach { (g, members) ->
            if (!IntelRules.isRealFamily(g, members, i.rels)) { members.forEach { it.group = "" }; i.families.remove(g) }
        }
        // the same person under a descriptive name: «мать Эцио» when «Мария Аудиторе» is Эцио's mother
        i.people.values.filter { it.name.first().isLowerCase() }.toList().forEach { d ->
            val m = Regex("^(мать|отец|брат|сестра|сын|дочь|жена|муж)\\s+(.+)$", RegexOption.IGNORE_CASE).find(d.name) ?: return@forEach
            val word = m.groupValues[1].lowercase(); val of = i.person(m.groupValues[2]) ?: return@forEach
            val kind = mapOf("мать" to "parent", "отец" to "parent", "брат" to "sibling", "сестра" to "sibling", "сын" to "child", "дочь" to "child", "жена" to "spouse", "муж" to "spouse")[word] ?: return@forEach
            val sex = if (word in setOf("мать", "сестра", "дочь", "жена")) "f" else "m"
            val real = i.rels.filter { r -> r.until == null && (r.a == of.name && r.kind == kind || r.b == of.name && IntelRules.inverse(r.kind) == kind) }
                .map { if (it.a == of.name) it.b else it.a }.filter { it != d.name && i.people[it]?.let { p -> p.sex.isBlank() || p.sex == sex } == true }.distinct()
            if (real.size == 1) mergePeople(i, d.name, real[0])
        }
        dedupeRels(i)
        // places
        i.places.keys.filter { IntelRules.isGenericPlace(it) || it in i.notPlaces || i.people.containsKey(it) }.forEach { i.places.remove(it) }
        val byKey = i.places.values.groupBy { IntelRules.placeKey(it.name) }.filterKeys { it.isNotEmpty() }
        byKey.values.filter { it.size > 1 }.forEach { same ->
            val keep = same.maxWith(compareBy<IPlace> { it.units.size }.thenBy { -it.name.length })
            same.filter { it !== keep }.forEach { mergePlaces(i, it.name, keep.name) }
        }
        // a short name inside a longer one: «Санта-Тринита» and «церковь Санта-Тринита»
        i.places.values.toList().forEach { a ->
            val ka = IntelRules.placeKey(a.name); if (ka.isEmpty() || a.name !in i.places) return@forEach
            i.places.values.toList().firstOrNull { b -> b !== a && b.name in i.places && IntelRules.placeKey(b.name).let { kb -> kb.isNotEmpty() && kb != ka && kb.containsAll(ka) } }
                ?.let { b -> if (a.units.size >= b.units.size) mergePlaces(i, b.name, a.name) else mergePlaces(i, a.name, b.name) }
        }
        i.places.values.forEach { it.about = cap(it.about) }
        // events
        i.events.forEachIndexed { k, e ->
            val d = cleanDate(e.date)
            val title = IntelRules.ruQuotes(cap(e.title)); val text = IntelRules.ruQuotes(cap(e.text))
            // «встреча» needs two people; one person doing something is a turn of the story
            val type = if (!e.mine && e.type == "meet" && e.people.size < 2) "turn" else e.type
            if (d != e.date || e.title != title || e.text != text || type != e.type) i.events[k] = IEvent(e.id, e.unit, title, text, type, e.imp, e.people, d, e.year, e.mine, e.pinned, e.gone)
        }
        val gone = HashSet<Long>()
        i.events.filter { !it.gone && !it.mine }.groupBy { it.unit }.values.forEach { list ->
            for (x in list.indices) for (y in x + 1 until list.size) {
                val a = list[x]; val b = list[y]
                if (a.id in gone || b.id in gone || !IntelRules.sameEvent(a, b)) continue
                val (keep, drop) = if (a.pinned || a.imp > b.imp || (a.imp == b.imp && a.text.length >= b.text.length)) a to b else b to a
                gone += drop.id
                val k = i.events.indexOf(keep)
                if (k >= 0) i.events[k] = IEvent(keep.id, keep.unit, keep.title, keep.text, keep.type, maxOf(a.imp, b.imp), (keep.people + drop.people).distinct(), keep.date.ifBlank { drop.date }, keep.year ?: drop.year, keep.mine, keep.pinned || drop.pinned, false)
            }
        }
        i.events.removeAll { it.id in gone }
        // themes: if every theme came out as a motif, the AI misread the field (before 0.12) — they're themes
        if (i.themes.size >= 3 && i.themes.values.all { it.motif }) i.themes.values.forEach { it.motif = false }
        mergeThemes(i)
        i.themes.values.forEach { it.desc = IntelRules.ruQuotes(cap(it.desc)) }
        i.entries.values.forEach { it.def = IntelRules.ruQuotes(cap(it.def)) }
        i.people.values.forEach { it.about = IntelRules.ruQuotes(it.about) }
        i.recaps.values.forEach { it.line = IntelRules.ruQuotes(cap(it.line)); it.details = IntelRules.ruQuotes(cap(it.details)); it.open = IntelRules.ruQuotes(it.open) }
    }

    /** Words that say nothing about which theme it is: «Оккультные темы» and «Магия и оккультизм» share «оккульт», not «тема». */
    private val THEME_FILLER = setOf("тема", "темы", "образ", "образы", "мотив", "мотивы", "человек", "человека", "жизнь", "жизни", "поиск", "поиски", "природа", "роль", "сила", "мира", "мир")

    /** The same theme under two names («Оккультные темы» / «Магия и оккультизм») becomes one. */
    fun mergeThemes(i: Intel) {
        fun stems(n: String) = n.lowercase().split(Regex("[^\\p{L}]+")).filter { it.length >= 6 && it !in THEME_FILLER }.map { it.take(6) }.toSet()
        val list = i.themes.values.sortedByDescending { it.weight.values.sum() + it.moments.size }
        val gone = HashSet<String>()
        for (a in list) {
            if (a.name in gone) continue
            for (b in list) {
                if (b === a || b.name in gone || b.motif != a.motif) continue
                if ((stems(a.name) intersect stems(b.name)).isEmpty()) continue
                b.weight.forEach { (u, w) -> a.weight[u] = maxOf(a.weight[u] ?: 0, w) }
                b.moments.filter { m -> a.moments.none { it.first == m.first } }.forEach { a.moments += it }
                a.people += b.people
                if (a.desc.isBlank()) a.desc = b.desc
                gone += b.name
            }
        }
        gone.forEach { i.themes.remove(it) }
    }
}
