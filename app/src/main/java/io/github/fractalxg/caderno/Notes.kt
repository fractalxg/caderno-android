package io.github.fractalxg.caderno

import android.content.Context
import android.graphics.BitmapFactory
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors

internal data class InkPoint(val x: Float, val y: Float, val time: Long, val pressure: Float)
internal data class PenStroke(
    val points: List<InkPoint>, val weight: Float, val kind: BrushKind = BrushKind.PEN, val color: Int = kind.defaultColor, val opacity: Float = 1f, val smoothing: Float = 1f, val intensity: Float = 0.37f, val markedAt: Long = 0L
)

internal data class PagePaper(val type: PaperType, val spacing: PaperSpacing)

internal data class DeletedPage(val id: String, val index: Int, val deletedAt: Long,
    val strokes: List<PenStroke>, val source: PageSource?, val paper: PagePaper)

internal data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val transcript: String = "",
    val pages: List<List<PenStroke>> = listOf(emptyList()),
    val updated: Long = System.currentTimeMillis(),
    val paperType: PaperType = PaperType.LINED,
    val paperSpacing: PaperSpacing = PaperSpacing(),
    val sources: Map<Int, PageSource> = emptyMap(),
    val pagePapers: Map<Int, PagePaper> = emptyMap(),
    val bookmarked: Boolean = false,
    val trashedAt: Long = 0L,
    val coverColor: Int = 0xFF564467.toInt(),
    val deletedPages: List<DeletedPage> = emptyList()
) {
    val filledPageCount get() = pages.indices.count { pages[it].isNotEmpty() || it in sources }
    val displayTitle get() = title.ifBlank { "Sem título" }

    fun paperFor(index: Int) = pagePapers[index] ?: PagePaper(paperType, paperSpacing)

    fun withPaper(index: Int, paper: PagePaper): Note {
        require(index >= 0)
        if (index in pages.indices && paperFor(index) == paper) return this
        val updatedPages = pagesThrough(index)
        val defaults = PagePaper(paperType, paperSpacing)
        val papers = if (paper == defaults && index in pages.indices) pagePapers - index
            else pagePapers + (index to paper)
        return copy(pages = updatedPages, pagePapers = papers)
    }

    fun firstSourcePage(): Int =
        if (pages.lastOrNull().isNullOrEmpty() && pages.lastIndex !in sources && pages.lastIndex !in pagePapers) pages.lastIndex.coerceAtLeast(0)
        else pages.size

    fun withSources(imported: List<PageSource>): Note {
        if (imported.isEmpty()) return this
        val first = firstSourcePage()
        val newPages = pages.toMutableList()
        val newSources = sources.toMutableMap()
        imported.forEachIndexed { offset, source ->
            val index = first + offset
            if (index == newPages.size) newPages.add(emptyList())
            newSources[index] = source
        }
        return copy(pages = newPages, sources = newSources)
    }

    fun withSourceLayout(index: Int, placements: List<PageSource>): Note {
        require(index >= 0 && placements.size <= maxSourcesPerPage)
        val source = stackSources(placements) ?: return copy(sources = sources - index)
        return copy(pages = pagesThrough(index), sources = sources + (index to source))
    }

    fun withoutPages(indices: Set<Int>): Note {
        val keptPages = mutableListOf<List<PenStroke>>()
        val keptSources = mutableMapOf<Int, PageSource>()
        val keptPapers = mutableMapOf<Int, PagePaper>()
        pages.forEachIndexed { index, strokes ->
            if (index !in indices) {
                sources[index]?.let { keptSources[keptPages.size] = it }
                pagePapers[index]?.let { keptPapers[keptPages.size] = it }
                keptPages.add(strokes)
            }
        }
        return if (keptPages.size == pages.size) this
        else copy(pages = keptPages.ifEmpty { listOf(emptyList()) }, sources = keptSources, pagePapers = keptPapers)
    }

    fun trashPages(indices: Set<Int>, time: Long): Note {
        val removed = indices.sorted().filter { it in pages.indices }.map { index ->
            DeletedPage(UUID.randomUUID().toString(), index, time, pages[index], sources[index], paperFor(index))
        }
        return withoutPages(indices).copy(deletedPages = deletedPages + removed)
    }

    fun restorePage(id: String): Note {
        val page = deletedPages.firstOrNull { it.id == id } ?: return this
        val singlePlaceholder = pages.size == 1 && pages[0].isEmpty() && sources.isEmpty() && pagePapers.isEmpty()
        val existing = if (singlePlaceholder) emptyList() else pages
        val pendingBefore = deletedPages.count { it.deletedAt == page.deletedAt && it.index < page.index }
        val index = (page.index - pendingBefore).coerceIn(0, existing.size)
        val restored = existing.toMutableList().apply { add(index, page.strokes) }
        val restoredSources = sources.mapKeys { (key, _) -> if (key >= index) key + 1 else key }.toMutableMap()
        page.source?.let { restoredSources[index] = it }
        val restoredPapers = pagePapers.mapKeys { (key, _) -> if (key >= index) key + 1 else key }.toMutableMap()
        if (page.paper != PagePaper(paperType, paperSpacing)) restoredPapers[index] = page.paper
        return copy(pages = restored, sources = restoredSources, pagePapers = restoredPapers,
            deletedPages = deletedPages.filterNot { it.id == id })
    }

    fun withPage(index: Int, strokes: List<PenStroke>): Note {
        require(index >= 0)
        val updatedPages = pagesThrough(index).toMutableList()
        updatedPages[index] = strokes
        return copy(pages = updatedPages)
    }

    private fun pagesThrough(index: Int): List<List<PenStroke>> =
        if (index < pages.size) pages else pages + List(index - pages.size + 1) { emptyList<PenStroke>() }
}

internal class NoteStore(context: Context) {
    private val preferences = context.getSharedPreferences("notes", Context.MODE_PRIVATE)
    private val appContext = context.applicationContext

    fun load(): List<Note> {
        val (saved, waiting) = synchronized(lock) { preferences.all to (inFlight + pending) }
        val notes = saved.mapNotNull { (id, raw) ->
            (raw as? String)?.let { readNote(id, it) }
        }.associateByTo(mutableMapOf(), Note::id)

        // Activity recreation can happen while a snapshot is queued or being written.
        for ((id, note) in waiting) {
            if (note == null) notes.remove(id) else notes[id] = note
        }
        return notes.values.sortedByDescending(Note::updated)
    }

    private fun readNote(id: String, raw: String): Note? = runCatching {
        val note = JSONObject(raw)
        val pages = note.optJSONArray("pages")?.let { entries ->
            List(entries.length()) { readStrokes(entries.getJSONArray(it)) }
        }?.takeIf { it.isNotEmpty() }
            ?: listOf(readStrokes(note.optJSONArray("ink") ?: JSONArray()))

        val paperType = PaperType.entries.find { it.name == note.optString("paperType") } ?: PaperType.LINED
        val spacing = PaperSpacing(note.readSpacing("lineSpacing"), note.readSpacing("dotSpacing"))
        val sources = mutableMapOf<Int, PageSource>()
        note.optJSONObject("sources")?.let { entries ->
            for (key in entries.keys()) {
                val index = key.toIntOrNull() ?: continue
                val source = entries.optJSONObject(key) ?: continue
                if (index in pages.indices) readSource(source)?.let { sources[index] = it }
            }
        }
        val normalizedPages = if (note.optBoolean("uniformPaper")) pages else pages.toMutableList().apply {
            for ((index, source) in sources.toMap()) {
                if (source.fixedPaper || this[index].isEmpty()) continue
                val sizedSource = if (source.aspect != null) source else {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(File(sourceDirectory(appContext, id), source.file).path, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) continue
                    source.copy(aspect = bounds.outWidth.toFloat() / bounds.outHeight)
                }
                val (migratedSource, migratedStrokes) = migrateSourcePlacement(sizedSource, this[index])
                sources[index] = migratedSource
                this[index] = migratedStrokes
            }
        }
        val papers = mutableMapOf<Int, PagePaper>()
        note.optJSONObject("pagePapers")?.let { entries ->
            for (key in entries.keys()) {
                val index = key.toIntOrNull() ?: continue
                if (index !in pages.indices) continue
                val paper = entries.optJSONObject(key) ?: continue
                val type = PaperType.entries.find { it.name == paper.optString("type") } ?: continue
                papers[index] = PagePaper(type, PaperSpacing(paper.readSpacing("lines"), paper.readSpacing("dots")))
            }
        }
        val trash = note.optJSONArray("deletedPages")
        val deleted = if (trash == null) emptyList() else (0 until trash.length()).mapNotNull { index ->
            val entry = trash.optJSONObject(index) ?: return@mapNotNull null
            val key = entry.optString("id").takeIf(noteIdPattern::matches) ?: return@mapNotNull null
            val type = PaperType.entries.find { it.name == entry.optString("type") } ?: paperType
            DeletedPage(key, entry.optInt("index").coerceAtLeast(0), entry.optLong("deletedAt"),
                readStrokes(entry.optJSONArray("strokes") ?: JSONArray()), entry.optJSONObject("source")?.let(::readSource),
                PagePaper(type, PaperSpacing(entry.readSpacing("lines"), entry.readSpacing("dots"))))
        }
        Note(id, note.getString("title"), note.getString("transcript"), normalizedPages, note.getLong("updated"),
            paperType, spacing, sources, papers, note.optBoolean("bookmarked"), note.optLong("trashedAt"),
            note.optInt("coverColor", 0xFF564467.toInt()), deleted)
    }.onFailure { Log.e("Caderno", "Falha ao abrir a nota", it) }.getOrNull()

    fun save(note: Note) = enqueue(note.id, note)

    suspend fun duplicate(note: Note): Note = withContext(Dispatchers.IO) {
        val duplicate = note.copy(id = UUID.randomUUID().toString(),
            title = "${note.displayTitle} (cópia)", updated = System.currentTimeMillis(), bookmarked = false, deletedPages = emptyList())
        val original = sourceDirectory(appContext, note.id)
        val target = sourceDirectory(appContext, duplicate.id)
        try {
            for (file in note.sources.values.flatMap(PageSource::parts).map(PageSource::file).distinct()) {
                File(original, file).copyTo(File(target, file))
            }
            save(duplicate)
            duplicate
        } catch (failure: Exception) {
            target.deleteRecursively()
            throw failure
        }
    }

    fun delete(id: String) = enqueue(id, null)

    private fun enqueue(id: String, note: Note?) {
        synchronized(lock) {
            pending[id] = note
            if (!scheduled) {
                scheduled = true
                writer.execute(::flush)
            }
        }
    }

    private fun flush() {
        while (true) {
            synchronized(lock) {
                if (pending.isEmpty()) {
                    scheduled = false
                    return
                }
                inFlight = pending.toMap()
                pending.clear()
            }
            try {
                val edit = preferences.edit()
                val removed = mutableMapOf<String, Set<String>>()
                for ((id, note) in inFlight) {
                    if (note == null) {
                        edit.remove(id)
                    } else {
                        if (noteIdPattern.matches(id)) {
                            val previous = preferences.getString(id, null)?.let(::storedSourceNames).orEmpty()
                            val remaining = (note.sources.values + note.deletedPages.mapNotNull { it.source }).flatMap(PageSource::parts).mapTo(mutableSetOf(), PageSource::file)
                            val deleted = previous - remaining
                            if (deleted.isNotEmpty()) removed[id] = deleted
                        }
                        edit.putString(id, encode(note))
                    }
                }
                if (edit.commit()) {
                    for ((id, files) in removed) {
                        val directory = sourceDirectory(appContext, id)
                        files.forEach { java.io.File(directory, it).delete() }
                    }
                    for ((id, note) in inFlight) {
                        if (note == null && noteIdPattern.matches(id)) sourceDirectory(appContext, id).deleteRecursively()
                    }
                } else Log.e("Caderno", "Falha ao gravar a nota em disco")
            } catch (failure: Exception) {
                Log.e("Caderno", "Falha ao salvar a nota", failure)
            } finally {
                synchronized(lock) { inFlight = emptyMap() }
            }
        }
    }

    private companion object {
        val writer = Executors.newSingleThreadExecutor()
        val lock = Any()
        val pending = mutableMapOf<String, Note?>()
        var inFlight = emptyMap<String, Note?>()
        var scheduled = false
    }
}

private fun readStrokes(strokes: JSONArray): List<PenStroke> = List(strokes.length()) { index ->
    val stroke = strokes.getJSONObject(index)
    val points = stroke.getJSONArray("points")
    val kind = BrushKind.entries.find { it.name == stroke.optString("kind") } ?: BrushKind.PEN
    PenStroke(List(points.length()) {
        val point = points.getJSONArray(it)
        InkPoint(point.getDouble(0).toFloat(), point.getDouble(1).toFloat(),
            point.getLong(2), point.getDouble(3).toFloat())
    }, stroke.getDouble("weight").toFloat(),
        kind, stroke.optInt("color", kind.defaultColor),
        stroke.optDouble("opacity", 1.0).toFloat().takeIf { it in 0f..1f } ?: 1f,
        stroke.optDouble("smoothing", 1.0).toFloat().takeIf { it in 0f..2f } ?: 1f,
        stroke.optDouble("intensity", 0.37).toFloat().takeIf { it in 0.12f..0.70f } ?: 0.37f,
        stroke.optLong("markedAt"))
}

private fun encodeStrokes(page: List<PenStroke>): JSONArray {
    val strokes = JSONArray()
    page.forEach { stroke ->
        val points = JSONArray()
        stroke.points.forEach {
            points.put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble())
                .put(it.time).put(it.pressure.toDouble()))
        }
        strokes.put(JSONObject().put("weight", stroke.weight.toDouble()).put("points", points).put("kind", stroke.kind.name).put("color", stroke.color).put("opacity", stroke.opacity.toDouble())
            .put("smoothing", stroke.smoothing.toDouble()).put("intensity", stroke.intensity.toDouble()).put("markedAt", stroke.markedAt))
    }
    return strokes
}

private fun readSource(source: JSONObject): PageSource? = readSource(source, true)

private fun readSource(source: JSONObject, readAdditional: Boolean): PageSource? {
    val file = source.optString("file").takeIf(sourceFileName::matches) ?: return null
    return PageSource(file, source.optString("title", "Fonte importada"),
        source.optDouble("aspect").toFloat().takeIf { it.isFinite() && it > 0f },
        source.optBoolean("fixedPaper"),
        source.optDouble("layoutScale", 1.0).toFloat().takeIf { it > 0f && it <= 1f } ?: 1f,
        source.optJSONObject("position")?.let { position ->
            fun coordinate(key: String) = position.optDouble(key, 0.5).toFloat()
                .takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 0.5f
            SourcePosition(coordinate("x"), coordinate("y"))
        },
        if (!readAdditional) emptyList() else source.optJSONArray("additional")?.let { items ->
            (0 until minOf(items.length(), maxSourcesPerPage - 1)).mapNotNull {
                items.optJSONObject(it)?.let { child -> readSource(child, false) }
            }
        }.orEmpty(),
        source.optDouble("rotation", 0.0).toFloat().takeIf { it.isFinite() && it in -180f..180f } ?: 0f)
}

private fun encodeSource(source: PageSource): JSONObject = JSONObject().put("file", source.file)
    .put("title", source.title).put("aspect", source.aspect?.toDouble())
    .put("fixedPaper", source.fixedPaper).put("layoutScale", source.layoutScale.toDouble())
    .put("rotation", source.rotation.toDouble())
    .put("position", source.position?.let { JSONObject().put("x", it.horizontal.toDouble()).put("y", it.vertical.toDouble()) })
    .put("additional", if (source.additional.isEmpty()) null else JSONArray().apply {
        source.additional.forEach { put(encodeSource(it.copy(additional = emptyList()))) }
    })

private fun encode(note: Note): String {
    val pages = JSONArray()
    note.pages.forEach { pages.put(encodeStrokes(it)) }
    val sources = JSONObject()
    note.sources.forEach { (index, source) ->
        sources.put(index.toString(), encodeSource(source))
    }
    val papers = JSONObject()
    note.pagePapers.forEach { (index, paper) ->
        papers.put(index.toString(), JSONObject().put("type", paper.type.name)
            .put("lines", paper.spacing.lines.toDouble()).put("dots", paper.spacing.dots.toDouble()))
    }
    val deleted = JSONArray()
    note.deletedPages.forEach { page ->
        deleted.put(JSONObject().put("id", page.id).put("index", page.index).put("deletedAt", page.deletedAt)
            .put("type", page.paper.type.name).put("lines", page.paper.spacing.lines.toDouble())
            .put("dots", page.paper.spacing.dots.toDouble()).put("strokes", encodeStrokes(page.strokes))
            .put("source", page.source?.let(::encodeSource)))
    }
    return JSONObject().put("coverColor", note.coverColor).put("deletedPages", deleted).put("uniformPaper", true).put("bookmarked", note.bookmarked).put("trashedAt", note.trashedAt)
        .put("pagePapers", papers).put("sources", sources).put("title", note.title).put("transcript", note.transcript)
        .put("pages", pages).put("updated", note.updated).put("paperType", note.paperType.name)
        .put("lineSpacing", note.paperSpacing.lines.toDouble())
        .put("dotSpacing", note.paperSpacing.dots.toDouble()).toString()
}
private fun JSONObject.readSpacing(key: String): Float =
    optDouble(key, 1.0).toFloat().takeIf { it in paperSpacingRange } ?: 1f
private val noteIdPattern = Regex("[0-9a-f-]{36}")
private val sourceFileName = Regex("[0-9a-f-]{36}\\.jpg")
private fun storedSourceNames(raw: String): Set<String> = runCatching {
    val note = JSONObject(raw)
    buildSet {
        note.optJSONObject("sources")?.let { sources ->
            for (key in sources.keys()) sources.optJSONObject(key)?.let(::readSource)?.let { source -> source.parts().forEach { add(it.file) } }
        }
        note.optJSONArray("deletedPages")?.let { pages ->
            for (index in 0 until pages.length()) {
                pages.optJSONObject(index)?.optJSONObject("source")?.let(::readSource)?.let { source -> source.parts().forEach { add(it.file) } }
            }
        }
    }
}.getOrDefault(emptySet())