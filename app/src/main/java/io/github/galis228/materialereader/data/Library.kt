package io.github.galis228.materialereader.data

import io.github.galis228.materialereader.parse.NaturalOrder
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.documentfile.provider.DocumentFile
import io.github.galis228.materialereader.parse.BookFormat
import io.github.galis228.materialereader.parse.BookParser
import io.github.galis228.materialereader.parse.ComicArchive
import io.github.galis228.materialereader.parse.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class Bookmark(val block: Int, val charPos: Int, val snippet: String, val chapter: String, val createdAt: Long)

/**
 * A highlight with an optional note. color = index in HighlightColors.
 * start/end are characters of the paragraph; -1 means the whole paragraph (highlights from 0.4–0.5).
 */
data class Highlight(val block: Int, val color: Int, val note: String, val createdAt: Long, val start: Int = -1, val end: Int = -1) {
    val whole get() = start < 0
    val isJournal get() = note.startsWith("📓") && start == 0 && end == 0
    fun text(blockText: String) = if (whole) blockText else blockText.substring(start.coerceIn(0, blockText.length), end.coerceIn(0, blockText.length))
}

data class BookEntry(
    val id: String,
    val title: String,
    val author: String,
    val format: BookFormat,
    val fileName: String,
    val hasCover: Boolean,
    val totalBlocks: Int,
    val words: Int,
    val position: Int = 0,
    val offset: Int = 0,
    val charPos: Int = 0,
    val progress: Float = 0f,
    val addedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = 0L,
    val readingMillis: Long = 0L,
    val sourceUri: String? = null,
    val bookmarks: List<Bookmark> = emptyList(),
    val highlights: List<Highlight> = emptyList(),
    /** 0 = by progress, 1 = marked as read, 2 = marked as unread. */
    val readMark: Int = 0,
    /** Bumped on every cover change so cached images refresh. */
    val coverRev: Long = 0L,
    val shelves: List<String> = emptyList(),
    val series: String = "",
    /** Number in the series; 0 = not set. */
    val seriesIndex: Float = 0f,
    /** Kept on the hidden shelf, out of the main list. */
    val hidden: Boolean = false,
    /** When the book was finished (by progress or by the mark); 0 = not yet. */
    val finishedAt: Long = 0L,
    val description: String = "",
    val year: String = "",
    val genres: List<String> = emptyList(),
    /** Printed pages, from online data; 0 = unknown. */
    val pages: Int = 0,
    /** Comics: reading direction of this book — 0 as in settings, 1 left to right, 2 right to left (manga). */
    val rtl: Int = 0,
    /** Reader settings for this book only (JSON of the changed keys); empty = the common settings. */
    val bookPrefs: String = "",
) {
    val started get() = lastOpenedAt > 0L
    val finished get() = when (readMark) { 1 -> true; 2 -> false; else -> progress >= 0.98f }
    val isComic get() = format.isComic
}

class Library private constructor(private val ctx: Context) {
    val appContext: Context get() = ctx
    private val dir = File(ctx.filesDir, "books").apply { mkdirs() }
    private val coversDir = File(ctx.filesDir, "covers").apply { mkdirs() }
    private val indexFile = File(ctx.filesDir, "library.json")
    private val mutex = Mutex()
    private val scanPrefs = ctx.getSharedPreferences("scanner", 0)

    private val _books = MutableStateFlow(load())
    val books: StateFlow<List<BookEntry>> = _books.asStateFlow()

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    @Volatile private var cached: Pair<String, ParsedBook>? = null
    /** Lives as long as the app: position saves that must finish even when the reader screen is gone. */
    private val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private var saveJob: kotlinx.coroutines.Job? = null

    /** Frees the parsed book kept for a quick reopen (on low memory). */
    fun dropCache() { cached = null }

    fun coverFile(id: String) = File(coversDir, "$id.png")
    fun bookFile(e: BookEntry) = File(dir, e.fileName)
    fun entry(id: String) = _books.value.firstOrNull { it.id == id }

    // ---------- import ----------

    /** Copies a picked document into app storage, parses it and adds it to the library. */
    suspend fun import(uri: Uri, sourceUri: String? = null): Result<BookEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val name = displayName(uri) ?: "book"
            // copied to a file first: a big comic or PDF never has to fit in memory
            val tmp = File(dir, ".import-${UUID.randomUUID()}")
            try {
                ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it, 256 * 1024) } } ?: error("Не удалось открыть файл")
                val format = detectFile(tmp, name) ?: error("Формат не поддерживается")
                if (format.isComic) {
                    val id = UUID.randomUUID().toString()
                    val fileName = "$id.${format.ext}"
                    val file = File(dir, fileName)
                    if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
                    addComic(file, format, id, fileName, name, sourceUri)
                } else importBytes(tmp.readBytes(), name, sourceUri).getOrThrow()
            } finally { tmp.delete() }
        }
    }

    /** The format of a file on disk, reading only its start (and a zip's list of names). */
    private fun detectFile(file: File, name: String): BookFormat? {
        BookFormat.fromName(name)?.let { return it }
        val head = file.inputStream().use { i -> ByteArray(4096).let { b -> b.copyOf(maxOf(0, i.read(b))) } }
        if (head.size > 4 && head[0] == 'P'.code.toByte() && head[1] == 'K'.code.toByte()) {
            if ("application/epub+zip" in String(head, 0, minOf(head.size, 200), Charsets.ISO_8859_1)) return BookFormat.EPUB
            return runCatching {
                java.util.zip.ZipFile(file).use { z ->
                    val names = z.entries().asSequence().map { it.name.lowercase() }.toList()
                    when {
                        names.any { it.endsWith(".fb2") } -> BookFormat.FB2_ZIP
                        "meta-inf/container.xml" in names -> BookFormat.EPUB
                        names.any { ComicArchive.isImage(it) } -> BookFormat.CBZ
                        else -> null
                    }
                }
            }.getOrNull()
        }
        return BookParser.detect(head, name)
    }

    /** Adds a comic already copied to [file]; a PDF with a real text layer is added as a text book instead. */
    private suspend fun addComic(file: File, format: BookFormat, id: String, fileName: String, name: String, sourceUri: String?): BookEntry {
        try {
            // a PDF with a real text layer is a book, not pictures: fonts, reflow and the AI work in it
            if (format == BookFormat.PDF && io.github.galis228.materialereader.parse.PdfText.supported) {
                val text = runCatching { io.github.galis228.materialereader.parse.PdfText.extract(file) }.getOrDefault("")
                val (pageCount, cover) = runCatching { ComicArchive.open(file, format).use { c -> c.pages.size to if (text.length >= 1500) c.page(0) else null } }.getOrDefault(1 to null)
                if (text.length >= 1500 && text.length / pageCount.coerceAtLeast(1) >= 400) {
                    file.delete()
                    val b = importBytes(text.toByteArray(), name.substringBeforeLast('.') + ".txt", sourceUri).getOrThrow()
                    if (cover != null && !b.hasCover && saveCover(b.id, cover)) editBook(b.id) { it.copy(hasCover = true, coverRev = System.currentTimeMillis()) }
                    return entry(b.id) ?: b
                }
            }
            // a comic already in the library (same title and page count) isn't added twice
            ComicArchive.open(file, format).use { c -> c.pages.size }.let { pages ->
                val t = ComicArchive.comicInfo(file, format)["Title"]?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').replace('_', ' ')
                _books.value.firstOrNull { it.isComic && it.totalBlocks == pages && normTitle(it.title) == normTitle(t) }?.let { file.delete(); return it }
            }
            val entry = ComicArchive.open(file, format).use { comic ->
                val info = ComicArchive.comicInfo(file, format)
                val title = info["Title"]?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.').replace('_', ' ')
                val hasCover = saveCover(id, comic.page(0))
                val ser = info["Series"]?.takeIf { it.isNotBlank() }?.let { it to (info["Number"]?.toFloatOrNull() ?: 0f) } ?: ComicArchive.seriesOf(title)
                val manga = info["Manga"]?.equals("YesAndRightToLeft", true) == true
                BookEntry(id, title, info["Writer"].orEmpty(), format, fileName, hasCover, comic.pages.size, 0, sourceUri = sourceUri,
                    series = ser?.first ?: "", seriesIndex = ser?.second ?: 0f, rtl = if (manga) 2 else 0)
            }
            mutex.withLock { _books.update { listOf(entry) + it }; save() }
            return entry
        } catch (e: Throwable) { file.delete(); throw e }
    }

    suspend fun importBytes(bytes: ByteArray, name: String, sourceUri: String? = null): Result<BookEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val format = BookParser.detect(bytes, name) ?: error("Формат не поддерживается")
            val id = UUID.randomUUID().toString()
            val fileName = "$id.${format.ext}"
            val file = File(dir, fileName)
            val entry: BookEntry
            if (format.isComic) {
                file.writeBytes(bytes)
                return@runCatching addComic(file, format, id, fileName, name, sourceUri)
            } else {
                val book = BookParser.parse(bytes, name, format)
                if (book.blocks.isEmpty()) error("В книге не найден текст")
                // the same book again (another edition or format, a second copy): the one in the library is kept
                _books.value.firstOrNull { !it.isComic && sameBook(it.title, it.author, book.title, book.author) }
                    ?.let { existing -> return@runCatching existing }
                file.writeBytes(bytes)
                val hasCover = book.cover?.let { saveCover(id, it) } ?: false
                entry = BookEntry(id, book.title, book.author, format, fileName, hasCover, book.blocks.size, book.wordCount, sourceUri = sourceUri,
                    description = book.description, year = book.year, genres = book.genres)
                cached = id to book
            }
            mutex.withLock {
                _books.update { listOf(entry) + it }
                save()
            }
            entry
        }
    }

    /**
     * A folder of manga pages: its images become one comic. A folder of chapter folders
     * becomes a series, one comic per chapter. Returns the added comics.
     */
    suspend fun importImageFolder(tree: Uri): Result<List<BookEntry>> = withContext(Dispatchers.IO) {
        runCatching {
            val cr = ctx.contentResolver
            fun children(docId: String): List<Triple<String, String, String>> { // id, name, mime
                val uri = android.provider.DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
                val out = ArrayList<Triple<String, String, String>>()
                cr.query(uri, arrayOf(android.provider.DocumentsContract.Document.COLUMN_DOCUMENT_ID, android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    android.provider.DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
                    while (c.moveToNext()) out += Triple(c.getString(0), c.getString(1) ?: "", c.getString(2) ?: "")
                }
                return out.sortedWith { a, b -> NaturalOrder.compare(a.second, b.second) }
            }
            // pages are streamed into the CBZ on disk one by one: a thick volume never sits in memory
            suspend fun pack(docId: String, title: String): BookEntry? {
                val imgs = children(docId).filter { ComicArchive.isImage(it.second) }
                if (imgs.isEmpty()) return null
                val id = UUID.randomUUID().toString()
                val fileName = "$id.${BookFormat.CBZ.ext}"
                val file = File(dir, fileName)
                java.util.zip.ZipOutputStream(file.outputStream().buffered()).use { z ->
                    z.setLevel(0)
                    imgs.forEachIndexed { i, (docIdImg, n, _) ->
                        z.putNextEntry(java.util.zip.ZipEntry("%05d_".format(i) + n.substringAfterLast('/')))
                        cr.openInputStream(android.provider.DocumentsContract.buildDocumentUriUsingTree(tree, docIdImg))?.use { it.copyTo(z) }
                        z.closeEntry()
                    }
                }
                return addComic(file, BookFormat.CBZ, id, fileName, "$title.cbz", null)
            }
            val rootId = android.provider.DocumentsContract.getTreeDocumentId(tree)
            val rootName = rootId.substringAfterLast(':').substringAfterLast('/').ifEmpty { "Манга" }
            val added = ArrayList<BookEntry>()
            pack(rootId, rootName)?.let { added += it }
            if (added.isEmpty()) {
                val dirs = children(rootId).filter { it.third == android.provider.DocumentsContract.Document.MIME_TYPE_DIR }
                dirs.forEachIndexed { i, (id, name, _) ->
                    val e = pack(id, "$rootName — $name") ?: return@forEachIndexed
                    setMeta(e.id, "$rootName — $name", "", rootName, (ComicArchive.seriesOf(name)?.second ?: (i + 1).toFloat()))
                    added += entry(e.id) ?: e
                }
            }
            if (added.isEmpty()) error("В папке нет изображений")
            added
        }
    }

    /** The books of a series in reading order: by number, unnumbered ones by title after them. */
    fun seriesBooks(series: String): List<BookEntry> {
        if (series.isBlank()) return emptyList()
        return _books.value.filter { it.series.equals(series, true) }
            .sortedWith { a, b -> when {
                a.seriesIndex > 0f && b.seriesIndex > 0f -> a.seriesIndex.compareTo(b.seriesIndex)
                a.seriesIndex > 0f -> -1
                b.seriesIndex > 0f -> 1
                else -> NaturalOrder.compare(a.title, b.title)
            } }
    }

    /** All series in the library, with their books in order. */
    fun allSeries(): Map<String, List<BookEntry>> =
        _books.value.filter { it.series.isNotBlank() }.groupBy { it.series.trim() }.mapValues { (k, _) -> seriesBooks(k) }.toSortedMap(String.CASE_INSENSITIVE_ORDER)

    /**
     * Makes [ordered] one series named [name], numbered 1, 2, 3… in that order (the order of the story);
     * [removed] leave it.
     */
    suspend fun setSeries(name: String, ordered: List<String>, removed: Collection<String> = emptyList()) {
        val n = name.trim()
        val pos = ordered.withIndex().associate { (i, id) -> id to (i + 1).toFloat() }
        editMany(pos.keys + removed) { b ->
            when {
                b.id in pos -> b.copy(series = n, seriesIndex = pos.getValue(b.id))
                b.id in removed -> b.copy(series = "", seriesIndex = 0f)
                else -> b
            }
        }
    }

    /**
     * One book dropped on another (or on a series): they become one series. A book on a series joins its end;
     * two loose books make a new series in story order. Returns the series name, or null if nothing changed.
     */
    suspend fun joinBooks(sourceId: String, target: String): String? {
        val src = entry(sourceId) ?: return null
        val targetSeries = if (target.startsWith("s:")) target.drop(2) else entry(target)?.series.orEmpty()
        if (targetSeries.isNotBlank()) {
            if (src.series.equals(targetSeries, true)) return null
            val order = seriesBooks(targetSeries).map { it.id } + sourceId
            setSeries(seriesBooks(targetSeries).firstOrNull()?.series ?: targetSeries, order)
            return targetSeries
        }
        val other = entry(target) ?: return null
        if (other.id == sourceId) return null
        // a book already in a series brings the loose one into it
        if (src.series.isNotBlank()) { setSeries(src.series, seriesBooks(src.series).map { it.id } + other.id); return src.series }
        val pair = SeriesGuess.smartOrder(listOf(other, src))
        val name = SeriesGuess.nameFor(pair)
        setSeries(name, pair.map { it.id })
        return name
    }

    /** The next volume or chapter of the same series, for reading straight on. */
    fun nextInSeries(id: String): BookEntry? {
        val e = entry(id) ?: return null
        if (e.series.isEmpty()) return null
        val order = seriesBooks(e.series).filter { !it.hidden || it.id == id }
        val i = order.indexOfFirst { it.id == id }
        return if (i < 0) null else order.getOrNull(i + 1)
    }

    /** A text copy of a PDF (Android 15+ reads the text layer), added to the library as its own book. */
    suspend fun pdfToText(id: String): Result<BookEntry> = withContext(Dispatchers.IO) {
        runCatching {
            val e = entry(id) ?: error("Книга не найдена")
            val text = io.github.galis228.materialereader.parse.PdfText.extract(bookFile(e))
            if (text.isBlank()) error("В этом PDF нет текстового слоя — это сканы страниц")
            val b = importBytes(text.toByteArray(), e.title + ".txt").getOrThrow()
            setMeta(b.id, e.title, e.author, e.series, e.seriesIndex)
            entry(b.id) ?: b
        }
    }

    /** Reading direction of one comic: 0 as in settings, 1 left to right, 2 right to left. */
    suspend fun setRtl(id: String, rtl: Int) = editBook(id) { it.copy(rtl = rtl) }

    /** Reader settings kept for one book (empty = the common ones). */
    suspend fun setBookPrefs(id: String, json: String) = editBook(id) { it.copy(bookPrefs = json) }

    suspend fun open(id: String): ParsedBook = withContext(Dispatchers.IO) {
        cached?.takeIf { it.first == id }?.let { return@withContext it.second }
        val e = entry(id) ?: error("Книга не найдена")
        val book = BookParser.parse(bookFile(e).readBytes(), e.fileName, e.format)
        cached = id to book
        book
    }

    suspend fun openComic(id: String): ComicArchive = withContext(Dispatchers.IO) {
        val e = entry(id) ?: error("Комикс не найден")
        ComicArchive.open(bookFile(e), e.format)
    }

    // ---------- progress & bookmarks ----------

    suspend fun updatePosition(id: String, position: Int, offset: Int, charPos: Int, addMillis: Long) {
        mutex.withLock { movePosition(id, position, offset, charPos, addMillis) }
        // reading time and achievements are counted outside the lock: other changes to the library don't wait for them
        if (addMillis > 0) withContext(Dispatchers.IO) {
            Stats.get(ctx).addReading(addMillis, entry(id)?.author.orEmpty())
            // achievements look at the whole library: once a minute is enough
            val now = System.currentTimeMillis()
            if (now - lastAchCheck > 60_000L) { lastAchCheck = now; Achievements.check(ctx) }
        }
    }

    private fun movePosition(id: String, position: Int, offset: Int, charPos: Int, addMillis: Long) {
        _books.update { list ->
            list.map {
                if (it.id != id) it else it.copy(
                    position = position, offset = offset, charPos = charPos,
                    progress = if (it.totalBlocks <= 1) 1f else position.toFloat() / (it.totalBlocks - 1),
                    finishedAt = if (it.finishedAt == 0L && it.totalBlocks > 1 && position.toFloat() / (it.totalBlocks - 1) >= 0.98f) System.currentTimeMillis() else it.finishedAt,
                    lastOpenedAt = System.currentTimeMillis(),
                    readingMillis = it.readingMillis + addMillis,
                )
            }
        }
        // page turns come often: the file is written once things settle, not on every page
        saveJob?.cancel()
        saveJob = scope.launch {
            kotlinx.coroutines.delay(2_000)
            mutex.withLock { save() }
            ContinueWidget.refresh(ctx)
        }
    }
    @Volatile private var lastAchCheck = 0L

    /** Writes the position now without making the caller wait (leaving the book, the app going to the background). */
    fun savePositionSoon(id: String, position: Int, offset: Int, charPos: Int) {
        // the library's own scope outlives the screen, so this finishes even when the reader is gone
        scope.launch {
            mutex.withLock { movePosition(id, position, offset, charPos, 0); saveJob?.cancel(); save() }
            ContinueWidget.refresh(ctx)
        }
    }

    suspend fun addBookmark(id: String, b: Bookmark) = editBook(id) { it.copy(bookmarks = (it.bookmarks + b).sortedBy { m -> m.block * 1_000_000L + m.charPos }) }
    suspend fun removeBookmark(id: String, createdAt: Long) = editBook(id) { it.copy(bookmarks = it.bookmarks.filterNot { m -> m.createdAt == createdAt }) }

    /** Adds a highlight, or replaces the one with the same createdAt. */
    suspend fun putHighlight(id: String, h: Highlight) = editBook(id) { e ->
        e.copy(highlights = (e.highlights.filterNot { it.createdAt == h.createdAt } + h).sortedWith(compareBy({ it.block }, { it.start })))
    }

    suspend fun removeHighlight(id: String, createdAt: Long) = editBook(id) { e -> e.copy(highlights = e.highlights.filterNot { it.createdAt == createdAt }) }

    suspend fun setReadMark(id: String, mark: Int) = editBook(id) {
        it.copy(readMark = mark, finishedAt = if (mark == 1) (it.finishedAt.takeIf { f -> f > 0 } ?: System.currentTimeMillis()) else if (mark == 2) 0L else it.finishedAt)
    }

    suspend fun setMeta(id: String, title: String, author: String, series: String, seriesIndex: Float) = editBook(id) {
        it.copy(title = title.trim().ifEmpty { it.title }, author = author.trim(), series = series.trim(), seriesIndex = seriesIndex)
    }


    // ---- Shelves: kept as their own list, so a shelf exists even while it's empty ----
    private val shelvesFile = File(ctx.filesDir, "shelves.json")
    private val _shelves = MutableStateFlow(loadShelves())
    /** All shelves in the person's order. */
    val shelfList: StateFlow<List<String>> = _shelves.asStateFlow()

    private fun loadShelves(): List<String> {
        val saved = runCatching { JSONArray(shelvesFile.readText()).let { a -> (0 until a.length()).map { a.getString(it) } } }.getOrNull()
        return (saved.orEmpty() + _books.value.flatMap { it.shelves }).distinct()
    }
    private fun saveShelves() = runCatching { shelvesFile.writeText(JSONArray(_shelves.value).toString()) }

    /** Creates a shelf; returns its name (trimmed), or the existing one with the same name. */
    fun createShelf(name: String): String? {
        val n = name.trim().take(40).ifEmpty { return null }
        _shelves.value.firstOrNull { it.equals(n, true) }?.let { return it }
        _shelves.value = _shelves.value + n; saveShelves(); return n
    }

    suspend fun renameShelf(old: String, new: String) {
        val n = new.trim().take(40)
        if (n.isEmpty() || n == old) return
        _shelves.value = _shelves.value.map { if (it == old) n else it }.distinct(); saveShelves()
        mutex.withLock {
            _books.update { list -> list.map { b -> if (old in b.shelves) b.copy(shelves = b.shelves.map { if (it == old) n else it }.distinct()) else b } }
            withContext(Dispatchers.IO) { save() }
        }
    }

    /** Brings back a shelf removed a moment ago: its place in the list and its books. */
    suspend fun restoreShelf(name: String, index: Int, ids: Collection<String>) {
        if (name in _shelves.value) return
        _shelves.value = _shelves.value.toMutableList().apply { add(index.coerceIn(0, size), name) }; saveShelves()
        mutex.withLock {
            _books.update { list -> list.map { b -> if (b.id in ids && name !in b.shelves) b.copy(shelves = b.shelves + name) else b } }
            withContext(Dispatchers.IO) { save() }
        }
    }

    suspend fun deleteShelf(name: String) {
        _shelves.value = _shelves.value - name; saveShelves()
        mutex.withLock {
            _books.update { list -> list.map { b -> if (name in b.shelves) b.copy(shelves = b.shelves - name) else b } }
            withContext(Dispatchers.IO) { save() }
        }
    }

    fun moveShelf(name: String, by: Int) {
        val l = _shelves.value.toMutableList(); val i = l.indexOf(name); val j = (i + by).coerceIn(0, l.lastIndex)
        if (i < 0 || i == j) return
        l.removeAt(i); l.add(j, name); _shelves.value = l; saveShelves()
    }

    /** Puts several books on a shelf at once (creating it if needed). */
    suspend fun addToShelf(ids: Collection<String>, name: String) {
        val n = createShelf(name) ?: return
        mutex.withLock {
            _books.update { list -> list.map { b -> if (b.id in ids && n !in b.shelves) b.copy(shelves = b.shelves + n) else b } }
            withContext(Dispatchers.IO) { save() }
        }
    }

    /** A shelf named after a series or an author, holding every book of it. Returns the shelf name and count. */
    suspend fun autoShelf(name: String, match: (BookEntry) -> Boolean): Pair<String, Int> {
        val ids = _books.value.filter(match).map { it.id }
        addToShelf(ids, name)
        return name to ids.size
    }

    /** The reading journal is gone: once, drop its entries (notes on an empty range starting with 📓). */
    suspend fun dropJournal(ctx: Context) {
        val p = ctx.getSharedPreferences("migrations", 0)
        if (p.getBoolean("journal_gone", false)) return
        val ids = _books.value.filter { b -> b.highlights.any { it.isJournal } }.map { it.id }
        if (ids.isNotEmpty()) editMany(ids) { b -> b.copy(highlights = b.highlights.filterNot { it.isJournal }) }
        p.edit().putBoolean("journal_gone", true).apply()
    }

    suspend fun editMany(ids: Collection<String>, change: (BookEntry) -> BookEntry) = mutex.withLock {
        _books.update { list -> list.map { if (it.id in ids) change(it) else it } }
        withContext(Dispatchers.IO) { save() }
    }

    suspend fun toggleShelf(id: String, name: String) = editBook(id) { b ->
        b.copy(shelves = if (name in b.shelves) b.shelves - name else b.shelves + name)
    }

    suspend fun setHidden(id: String, hidden: Boolean) = editBook(id) { it.copy(hidden = hidden) }

    /**
     * Description, year, genres and page count: first from the book file itself, then from Open Library.
     * Returns false if nothing new was found.
     */
    suspend fun fetchInfo(id: String): Boolean {
        val e = entry(id) ?: return false
        var desc = e.description; var year = e.year; var genres = e.genres; var pages = e.pages
        if (!e.isComic && desc.isEmpty()) runCatching { open(id) }.getOrNull()?.let { b ->
            desc = b.description; if (year.isEmpty()) year = b.year; if (genres.isEmpty()) genres = b.genres
        }
        if (desc.isEmpty() || year.isEmpty() || pages == 0) withContext(Dispatchers.IO) {
            runCatching {
                fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
                val q = "title=${enc(e.title.substringBefore(" / ").take(80))}" + if (e.author.isNotEmpty()) "&author=${enc(e.author.split(',').first().trim())}" else ""
                val doc = JSONObject(String(Opds.get("https://openlibrary.org/search.json?$q&limit=1&fields=key,first_publish_year,number_of_pages_median,subject"), Charsets.UTF_8))
                    .optJSONArray("docs")?.optJSONObject(0) ?: return@runCatching
                if (year.isEmpty()) year = doc.optInt("first_publish_year").takeIf { it > 0 }?.toString().orEmpty()
                if (pages == 0) pages = doc.optInt("number_of_pages_median")
                if (genres.isEmpty()) genres = doc.optJSONArray("subject")?.let { a -> (0 until minOf(a.length(), 5)).map { a.getString(it) } }.orEmpty()
                if (desc.isEmpty()) doc.optString("key").takeIf { it.startsWith("/works/") }?.let { key ->
                    val w = JSONObject(String(Opds.get("https://openlibrary.org$key.json"), Charsets.UTF_8))
                    desc = (w.opt("description") as? JSONObject)?.optString("value") ?: w.optString("description")
                }
            }
        }
        if (desc == e.description && year == e.year && genres == e.genres && pages == e.pages) return false
        editBook(id) { it.copy(description = desc.trim().take(3000), year = year, genres = genres, pages = pages) }
        return true
    }

    /** Re-reads the index after a backup was restored. */
    suspend fun reload() { mutex.withLock { _books.value = load(); cached = null }; _shelves.value = loadShelves() }

    /** Replaces the cover with an image (any format Android can decode). */
    suspend fun setCover(id: String, bytes: ByteArray): Boolean {
        val ok = withContext(Dispatchers.IO) { saveCover(id, bytes) }
        if (ok) editBook(id) { it.copy(hasCover = true, coverRev = System.currentTimeMillis()) }
        return ok
    }

    /** Takes the cover from the book file again (or removes it if the book has none). */
    suspend fun resetCover(id: String) {
        val e = entry(id) ?: return
        val bytes = withContext(Dispatchers.IO) {
            runCatching {
                if (e.isComic) ComicArchive.open(bookFile(e), e.format).use { it.page(0) }
                else BookParser.parse(bookFile(e).readBytes(), e.fileName, e.format).cover
            }.getOrNull()
        }
        val ok = bytes != null && withContext(Dispatchers.IO) { saveCover(id, bytes) }
        if (!ok) withContext(Dispatchers.IO) { coverFile(id).delete() }
        editBook(id) { it.copy(hasCover = ok, coverRev = System.currentTimeMillis()) }
    }

    private suspend fun editBook(id: String, f: (BookEntry) -> BookEntry) = mutex.withLock {
        _books.update { list -> list.map { if (it.id == id) f(it) else it } }
        withContext(Dispatchers.IO) { save() }
    }

    /** Copies of the same book: groups of two or more, the one to keep first. */
    fun duplicates(): List<List<BookEntry>> {
        val ai = io.github.galis228.materialereader.ai.IntelRepo.get(ctx).knownBooks()
        val groups = ArrayList<MutableList<BookEntry>>()
        for (b in _books.value) {
            val g = groups.firstOrNull { g -> g[0].isComic == b.isComic && sameBook(g[0].title, g[0].author, b.title, b.author) && (!b.isComic || g[0].totalBlocks == b.totalBlocks) }
            if (g != null) g += b else groups += mutableListOf(b)
        }
        // keep the copy with the most of the reader in it: AI reading, quotes, bookmarks, how far
        return groups.filter { it.size > 1 }.map { g -> g.sortedByDescending { b ->
            (if (b.id in ai) 1_000_000L else 0L) + (b.highlights.size + b.bookmarks.size) * 1_000L + (b.progress * 999).toLong() + if (b.lastOpenedAt > 0) 1 else 0
        } }
    }

    /** Folds each group of copies into one book: quotes, bookmarks, shelves and the furthest place are kept; the other copies go. */
    suspend fun removeDuplicates(): Int {
        var removed = 0
        for (g in duplicates()) {
            val keep = g[0]; val rest = g.drop(1)
            val furthest = (listOf(keep) + rest).maxBy { it.progress }
            editBook(keep.id) { k ->
                k.copy(
                    highlights = (k.highlights + rest.filter { it.totalBlocks == k.totalBlocks }.flatMap { it.highlights }).distinctBy { Triple(it.block, it.start, it.end) },
                    bookmarks = (k.bookmarks + rest.filter { it.totalBlocks == k.totalBlocks }.flatMap { it.bookmarks }).distinctBy { it.block to it.charPos },
                    shelves = (k.shelves + rest.flatMap { it.shelves }).distinct(),
                    readMark = if (k.readMark != 0) k.readMark else rest.firstOrNull { it.readMark != 0 }?.readMark ?: 0,
                    finishedAt = maxOf(k.finishedAt, rest.maxOf { it.finishedAt }),
                    lastOpenedAt = maxOf(k.lastOpenedAt, rest.maxOf { it.lastOpenedAt }),
                ).let { if (furthest !== keep && furthest.totalBlocks == k.totalBlocks) it.copy(position = furthest.position, offset = furthest.offset, charPos = furthest.charPos) else it }
            }
            rest.forEach { delete(it.id); removed++ }
        }
        return removed
    }

    // ---------- removing with «Отменить» ----------

    /** Books just removed: their files stay until the undo time is over (or until the next start, if the app is closed first). */
    private val trash = java.util.concurrent.ConcurrentHashMap<String, BookEntry>()
    private val trashPrefs = ctx.getSharedPreferences("trash", 0)

    init {
        // books removed just before the app was closed: their files go now
        val left = trashPrefs.all.mapValues { it.value as? String ?: "" }
        if (left.isNotEmpty()) {
            trashPrefs.edit().clear().apply()
            scope.launch { left.forEach { (id, file) -> if (_books.value.none { it.id == id }) purge(id, file) } }
        }
    }

    private fun purge(id: String, fileName: String) {
        runCatching {
            if (fileName.isNotEmpty()) { File(dir, fileName).delete(); File(dir, ".$fileName.pages").deleteRecursively() }
            coverFile(id).delete()
            io.github.galis228.materialereader.ai.AiHistory.get(ctx).removeBook(id)
        }
    }

    /** Takes books out of the library at once; their files are removed only after [keepMs], so [restore] can bring them back. */
    suspend fun remove(ids: Collection<String>, keepMs: Long = 10_000L): List<BookEntry> {
        val gone = mutex.withLock {
            val list = _books.value.filter { it.id in ids }
            if (list.isEmpty()) return emptyList()
            list.forEach { trash[it.id] = it; trashPrefs.edit().putString(it.id, it.fileName).apply() }
            _books.update { l -> l.filterNot { it.id in ids } }
            withContext(Dispatchers.IO) { save() }
            if (cached?.first in ids) cached = null
            list
        }
        scope.launch {
            kotlinx.coroutines.delay(keepMs)
            gone.forEach { e ->
                if (trash.remove(e.id) != null) {
                    mutex.withLock { if (_books.value.none { it.id == e.id }) { purge(e.id, e.fileName); e.sourceUri?.let { ignored = ignored + it } } }
                    trashPrefs.edit().remove(e.id).apply()
                }
            }
        }
        return gone
    }

    /** Puts books removed a moment ago back, with their progress, quotes and shelves. */
    suspend fun restore(entries: List<BookEntry>) = mutex.withLock {
        val back = entries.filter { trash.remove(it.id) != null }
        if (back.isEmpty()) return@withLock
        back.forEach { trashPrefs.edit().remove(it.id).apply() }
        _books.update { l -> l + back.filter { b -> l.none { it.id == b.id } } }
        withContext(Dispatchers.IO) { save() }
    }

    suspend fun delete(id: String) = mutex.withLock {
        val e = entry(id) ?: return@withLock
        _books.update { list -> list.filterNot { it.id == id } }
        withContext(Dispatchers.IO) {
            bookFile(e).delete(); File(dir, ".${e.fileName}.pages").deleteRecursively(); coverFile(id).delete(); save()
            io.github.galis228.materialereader.ai.AiHistory.get(ctx).removeBook(id)
            // remember deleted scanned files so the scanner doesn't bring them back
            e.sourceUri?.let { ignored = ignored + it }
        }
        if (cached?.first == id) cached = null
    }

    /** Book files and covers that no book in the library points to (left by a crash mid-import or an old version). */
    suspend fun dropOrphans() = mutex.withLock {
        withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis()
            val files = _books.value.map { it.fileName }.toHashSet() + trash.values.map { it.fileName } + trashPrefs.all.values.filterIsInstance<String>()
            val ids = _books.value.map { it.id }.toHashSet() + trash.keys + trashPrefs.all.keys
            dir.listFiles()?.forEach { f ->
                val name = f.name
                val owner = if (name.startsWith(".") && name.endsWith(".pages")) name.removePrefix(".").removeSuffix(".pages") else name
                if (!name.startsWith(".import-") && owner !in files && now - f.lastModified() > 86_400_000L) f.deleteRecursively()
            }
            coversDir.listFiles()?.forEach { f -> if (f.nameWithoutExtension !in ids && now - f.lastModified() > 86_400_000L) f.delete() }
        }
    }

    // ---------- folder scanner ----------

    var folders: List<String>
        get() = scanPrefs.getStringSet("folders", emptySet())!!.sorted()
        private set(v) { scanPrefs.edit().putStringSet("folders", v.toSet()).apply() }

    private var ignored: Set<String>
        get() = scanPrefs.getStringSet("ignored", emptySet())!!
        set(v) { scanPrefs.edit().putStringSet("ignored", v).apply() }

    private val _folderList = MutableStateFlow(folders)
    val folderList: StateFlow<List<String>> = _folderList.asStateFlow()

    fun addFolder(tree: Uri) {
        ctx.contentResolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        folders = (folders + tree.toString()).distinct()
        _folderList.value = folders
    }

    fun removeFolder(tree: String) {
        runCatching { ctx.contentResolver.releasePersistableUriPermission(Uri.parse(tree), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        folders = folders - tree
        _folderList.value = folders
    }

    fun folderName(tree: String): String =
        Uri.parse(tree).lastPathSegment?.substringAfter(':')?.ifEmpty { "Память телефона" } ?: tree

    /** Finds supported files in the chosen folders and imports new ones. Returns how many were added. */
    suspend fun scan(): Int = withContext(Dispatchers.IO) {
        if (_scanning.value) return@withContext 0
        _scanning.value = true
        try {
            val known = _books.value.mapNotNull { it.sourceUri }.toSet() + ignored
            var added = 0
            val failed = HashSet<String>()
            for (tree in folders) {
                val root = runCatching { DocumentFile.fromTreeUri(ctx, Uri.parse(tree)) }.getOrNull() ?: continue
                for (f in walk(root, 0)) {
                    val uri = f.uri.toString()
                    if (uri in known) continue
                    if (f.length() > MAX_SIZE) continue
                    // a copy of a book already in the library comes back as that book: remember the file, don't read it on every start
                    import(f.uri, sourceUri = uri).onSuccess { b -> if (b.sourceUri == uri) added++ else failed += uri }.onFailure { failed += uri }
                }
            }
            if (failed.isNotEmpty()) ignored = ignored + failed
            added
        } finally { _scanning.value = false }
    }

    private fun walk(dir: DocumentFile, depth: Int): Sequence<DocumentFile> = sequence {
        if (depth > 8) return@sequence
        for (f in runCatching { dir.listFiles() }.getOrDefault(emptyArray())) {
            val name = f.name ?: continue
            if (name.startsWith(".")) continue
            if (f.isDirectory) yieldAll(walk(f, depth + 1))
            else if (BookFormat.fromName(name).let { it != null && it != BookFormat.PDF }) yield(f) // PDFs in folders are mostly documents, not books
        }
    }

    // ---------- storage ----------

    private fun saveCover(id: String, bytes: ByteArray): Boolean = runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > 900) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return false
        coverFile(id).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
        true
    }.getOrDefault(false)

    private fun displayName(uri: Uri): String? =
        runCatching {
            ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    private fun save() {
        val arr = JSONArray()
        for (b in _books.value) arr.put(JSONObject().apply {
            put("id", b.id); put("title", b.title); put("author", b.author); put("format", b.format.name)
            put("file", b.fileName); put("cover", b.hasCover); put("total", b.totalBlocks); put("words", b.words)
            put("pos", b.position); put("off", b.offset); put("char", b.charPos); put("progress", b.progress.toDouble())
            put("added", b.addedAt); put("opened", b.lastOpenedAt); put("millis", b.readingMillis)
            b.sourceUri?.let { put("source", it) }
            put("readMark", b.readMark); put("coverRev", b.coverRev)
            put("shelves", JSONArray(b.shelves)); put("series", b.series); put("seriesIndex", b.seriesIndex.toDouble())
            put("hidden", b.hidden); put("finishedAt", b.finishedAt)
            put("description", b.description); put("year", b.year); put("genres", JSONArray(b.genres)); put("pages", b.pages)
            put("rtl", b.rtl); put("bookPrefs", b.bookPrefs)
            put("highlights", JSONArray().apply {
                b.highlights.forEach { h -> put(JSONObject().put("block", h.block).put("color", h.color).put("note", h.note).put("created", h.createdAt).put("start", h.start).put("end", h.end)) }
            })
            put("bookmarks", JSONArray().apply {
                b.bookmarks.forEach { m ->
                    put(JSONObject().put("block", m.block).put("char", m.charPos).put("snippet", m.snippet)
                        .put("chapter", m.chapter).put("created", m.createdAt))
                }
            })
        })
        val tmp = File(indexFile.path + ".tmp")
        tmp.writeText(arr.toString())
        // the previous good copy is kept: if the file is ever damaged, the library comes back from it
        if (indexFile.exists()) indexFile.copyTo(File(indexFile.path + ".bak"), overwrite = true)
        if (!tmp.renameTo(indexFile)) { indexFile.delete(); tmp.renameTo(indexFile) }
    }

    /** The library index; a damaged file is never silently replaced by an empty library. */
    private fun load(): List<BookEntry> {
        if (!indexFile.exists()) return emptyList()
        parse(indexFile)?.let { return it }
        runCatching { indexFile.copyTo(File(ctx.filesDir, "library.broken-${System.currentTimeMillis()}.json"), overwrite = true) }
        return parse(File(indexFile.path + ".bak")) ?: emptyList()
    }

    private fun parse(file: File): List<BookEntry>? = if (!file.exists()) null else runCatching {
        val arr = JSONArray(file.readText())
        (0 until arr.length()).mapNotNull { i ->
            runCatching {
                val o = arr.getJSONObject(i)
                val bm = o.optJSONArray("bookmarks")
                val hl = o.optJSONArray("highlights")
                BookEntry(
                    o.getString("id"), o.getString("title"), o.optString("author"), BookFormat.valueOf(o.getString("format")),
                    o.getString("file"), o.optBoolean("cover"), o.getInt("total"), o.optInt("words"),
                    o.optInt("pos"), o.optInt("off"), o.optInt("char"),
                    o.optDouble("progress").toFloat().takeUnless { it.isNaN() } ?: 0f,
                    o.optLong("added"), o.optLong("opened"), o.optLong("millis"),
                    o.optString("source").ifEmpty { null },
                    if (bm == null) emptyList() else (0 until bm.length()).map { j ->
                        val m = bm.getJSONObject(j)
                        Bookmark(m.getInt("block"), m.optInt("char"), m.optString("snippet"), m.optString("chapter"), m.getLong("created"))
                    },
                    if (hl == null) emptyList() else (0 until hl.length()).map { j ->
                        val h = hl.getJSONObject(j)
                        Highlight(h.getInt("block"), h.optInt("color"), h.optString("note"), h.optLong("created"), h.optInt("start", -1), h.optInt("end", -1))
                    },
                    o.optInt("readMark"), o.optLong("coverRev"),
                    o.optJSONArray("shelves")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                    o.optString("series"), o.optDouble("seriesIndex", 0.0).toFloat(),
                    o.optBoolean("hidden"), o.optLong("finishedAt"),
                    o.optString("description"), o.optString("year"),
                    o.optJSONArray("genres")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(),
                    o.optInt("pages"),
                    o.optInt("rtl"), o.optString("bookPrefs"),
                )
            }.getOrNull()
        }
    }.getOrNull()

    companion object {
        private const val MAX_SIZE = 300L * 1024 * 1024

        @Volatile private var instance: Library? = null
        fun get(ctx: Context): Library = instance ?: synchronized(this) {
            instance ?: Library(ctx.applicationContext).also { instance = it }
        }
    }
}

/** Titles compared without case, «ё», punctuation and edition notes in brackets. */
fun normTitle(t: String) = t.lowercase().replace('ё', 'е').replace(Regex("\\(.*?\\)|\\[.*?]"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

/** The same book: same title, and the same author by surname (or no author on one side). */
fun sameBook(t1: String, a1: String, t2: String, a2: String): Boolean {
    if (normTitle(t1).isEmpty() || normTitle(t1) != normTitle(t2)) return false
    val s1 = normTitle(a1).split(' ').lastOrNull().orEmpty(); val s2 = normTitle(a2).split(' ').lastOrNull().orEmpty()
    return s1.isEmpty() || s2.isEmpty() || s1 == s2
}
