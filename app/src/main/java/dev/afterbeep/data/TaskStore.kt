package dev.afterbeep.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * A named Do Not Disturb announcement: pick one in Settings and, while DND is on, every call is
 * answered instantly (no ringing) and hears this task's audio, then the beep, then gets recorded —
 * instead of the normal ring / default-or-contact-greeting flow. See Engine#pickDndGreeting.
 */
data class DndTask(val id: String, val name: String)

class TaskStore(ctx: Context, val dir: File) {
    private val prefs = ctx.getSharedPreferences("dnd_tasks", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<List<DndTask>> = _state.asStateFlow()

    init { dir.mkdirs() }

    fun file(id: String): File = File(dir, "$id.wav")

    private fun load(): List<DndTask> = runCatching {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(DndTask(o.getString("id"), o.getString("name")))
            }
        }
    }.getOrDefault(emptyList())

    private fun persist(list: List<DndTask>) {
        val arr = JSONArray()
        list.forEach { t -> arr.put(JSONObject().put("id", t.id).put("name", t.name)) }
        prefs.edit().putString(KEY, arr.toString()).apply()
        _state.value = list
    }

    fun add(name: String): DndTask {
        val task = DndTask(UUID.randomUUID().toString().take(8), name.ifBlank { "Task ${_state.value.size + 1}" })
        persist(_state.value + task)
        return task
    }

    fun rename(id: String, name: String) {
        if (name.isBlank()) return
        persist(_state.value.map { if (it.id == id) it.copy(name = name) else it })
    }

    fun remove(id: String) {
        file(id).delete()
        persist(_state.value.filterNot { it.id == id })
    }

    companion object { private const val KEY = "list" }
}
