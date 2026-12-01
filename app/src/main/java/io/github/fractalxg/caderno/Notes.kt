package io.github.fractalxg.caderno

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

internal data class InkPoint(val x: Float, val y: Float, val time: Long, val pressure: Float)
internal data class PenStroke(val points: List<InkPoint>, val weight: Float)

internal data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val transcript: String = "",
    val ink: List<PenStroke> = emptyList(),
    val updated: Long = System.currentTimeMillis()
) {
    val displayTitle get() = title.ifBlank { "Sem título" }
}

internal class NoteStore(context: Context) {
    private val preferences = context.getSharedPreferences("notes", Context.MODE_PRIVATE)

    fun load(): List<Note> = preferences.all.mapNotNull { (id, raw) ->
        if (raw !is String) return@mapNotNull null
        runCatching {
            val note = JSONObject(raw)
            Note(
                id, note.getString("title"), note.getString("transcript"),
                note.getJSONArray("ink").map { index, strokes ->
                    val stroke = strokes.getJSONObject(index)
                    PenStroke(
                        stroke.getJSONArray("points").map { i, points ->
                            val point = points.getJSONArray(i)
                            InkPoint(point.getDouble(0).toFloat(), point.getDouble(1).toFloat(),
                                point.getLong(2), point.getDouble(3).toFloat())
                        },
                        stroke.getDouble("weight").toFloat()
                    )
                },
                note.getLong("updated")
            )
        }.onFailure { android.util.Log.e("Caderno", "Falha ao abrir a nota", it) }.getOrNull()
    }.sortedByDescending(Note::updated)

    fun save(note: Note) {
        val strokes = JSONArray()
        note.ink.forEach { stroke ->
            val points = JSONArray()
            stroke.points.forEach {
                points.put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble())
                    .put(it.time).put(it.pressure.toDouble()))
            }
            strokes.put(JSONObject().put("weight", stroke.weight.toDouble()).put("points", points))
        }
        val data = JSONObject().put("title", note.title).put("transcript", note.transcript)
            .put("ink", strokes).put("updated", note.updated)
        preferences.edit().putString(note.id, data.toString()).apply()
    }

    fun delete(id: String) = preferences.edit().remove(id).apply()
}

private inline fun <T> JSONArray.map(transform: (Int, JSONArray) -> T): List<T> =
    List(length()) { transform(it, this) }
