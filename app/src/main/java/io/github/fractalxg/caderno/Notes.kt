package io.github.fractalxg.caderno

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.Executors

internal data class InkPoint(val x: Float, val y: Float, val time: Long, val pressure: Float)
internal data class PenStroke(
    val points: List<InkPoint>, val weight: Float, val kind: BrushKind = BrushKind.PEN, val color: Int = kind.defaultColor, val opacity: Float = 1f, val smoothing: Float = 1f
)

internal data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val transcript: String = "",
    val pages: List<List<PenStroke>> = listOf(emptyList()),
    val updated: Long = System.currentTimeMillis(),
    val paperType: PaperType = PaperType.LINED,
    val paperSpacing: PaperSpacing = PaperSpacing(),
    val sources: Map<Int, PageSource> = emptyMap()
) {
    val filledPageCount get() = pages.indices.count { pages[it].isNotEmpty() || it in sources }
    val displayTitle get() = title.ifBlank { "Sem título" }

    fun firstSourcePage(): Int =
        if (pages.lastOrNull().isNullOrEmpty() && pages.lastIndex !in sources) pages.lastIndex.coerceAtLeast(0)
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

    fun withoutPages(indices: Set<Int>): Note {
        val keptPages = mutableListOf<List<PenStroke>>()
        val keptSources = mutableMapOf<Int, PageSource>()
        pages.forEachIndexed { index, strokes ->
            if (index !in indices) {
                sources[index]?.let { keptSources[keptPages.size] = it }
                keptPages.add(strokes)
            }
        }
        return if (keptPages.size == pages.size) this
        else copy(pages = keptPages.ifEmpty { listOf(emptyList()) }, sources = keptSources)
    }

    fun withPage(index: Int, strokes: List<PenStroke>): Note {
        require(index in 0..pages.size)
        val updatedPages = pages.toMutableList()
        if (index == pages.size) updatedPages.add(strokes) else updatedPages[index] = strokes
        return copy(pages = updatedPages)
    }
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
                val file = source.optString("file")
                if (index in pages.indices && sourceFileName.matches(file)) {
                    sources[index] = PageSource(file, source.optString("title", "Fonte importada"),
                        source.optDouble("aspect").toFloat().takeIf { it.isFinite() && it > 0f },
                        fixedPaper = source.optBoolean("fixedPaper"))
                }
            }
        }
        Note(id, note.getString("title"), note.getString("transcript"), pages, note.getLong("updated"),
            paperType, spacing, sources)
    }.onFailure { Log.e("Caderno", "Falha ao abrir a nota", it) }.getOrNull()

    fun save(note: Note) = enqueue(note.id, note)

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
                            val remaining = note.sources.values.mapTo(mutableSetOf(), PageSource::file)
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
        stroke.optDouble("smoothing", 1.0).toFloat().takeIf { it in 0f..2f } ?: 1f)
}

private fun encode(note: Note): String {
    val pages = JSONArray()
    note.pages.forEach { page ->
        val strokes = JSONArray()
        page.forEach { stroke ->
            val points = JSONArray()
            stroke.points.forEach {
                points.put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble())
                    .put(it.time).put(it.pressure.toDouble()))
            }
            strokes.put(JSONObject().put("weight", stroke.weight.toDouble()).put("points", points).put("kind", stroke.kind.name).put("color", stroke.color).put("opacity", stroke.opacity.toDouble())
                .put("smoothing", stroke.smoothing.toDouble()))
        }
        pages.put(strokes)
    }
    val sources = JSONObject()
    note.sources.forEach { (index, source) ->
        sources.put(index.toString(), JSONObject().put("file", source.file).put("title", source.title).put("aspect", source.aspect?.toDouble()).put("fixedPaper", source.fixedPaper))
    }
    return JSONObject().put("sources", sources).put("title", note.title).put("transcript", note.transcript)
        .put("pages", pages).put("updated", note.updated).put("paperType", note.paperType.name)
        .put("lineSpacing", note.paperSpacing.lines.toDouble())
        .put("dotSpacing", note.paperSpacing.dots.toDouble()).toString()
}
private fun JSONObject.readSpacing(key: String): Float =
    optDouble(key, 1.0).toFloat().takeIf { it in paperSpacingRange } ?: 1f
private val noteIdPattern = Regex("[0-9a-f-]{36}")
private val sourceFileName = Regex("[0-9a-f-]{36}\\.jpg")
private fun storedSourceNames(raw: String): Set<String> = runCatching {
    val sources = JSONObject(raw).optJSONObject("sources") ?: return emptySet()
    sources.keys().asSequence().mapNotNull { key ->
        sources.optJSONObject(key)?.optString("file")?.takeIf(sourceFileName::matches)
    }.toSet()
}.getOrDefault(emptySet())