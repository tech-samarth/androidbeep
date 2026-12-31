package dev.afterbeep.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** A caller who hears their own greeting instead of the default one. */
data class ContactGreeting(
    /** Last-10-digits key used to match the incoming number — same normalization Engine#digitsTail uses. */
    val digits: String,
    /** Number as picked, kept for display. */
    val number: String,
    /** Contact display name, if the picker resolved one. */
    val name: String?,
)

/**
 * Per-contact greetings live at <dataDir>/greetings/<digits>.wav. The engine (running as the shell
 * user) matches an incoming call's number against these the same way it already matches the
 * "favourites ring through" list, so the mapping just needs to reach config.json — see
 * [EngineController.syncConfig] and Engine#pickGreeting.
 *
 * The list of contacts is small, so it's kept in SharedPreferences; only the wav files themselves
 * live in [dir].
 */
class ContactGreetingStore(ctx: Context, val dir: File) {
    private val prefs = ctx.getSharedPreferences("contact_greetings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<List<ContactGreeting>> = _state.asStateFlow()

    init { dir.mkdirs() }

    fun file(digits: String): File = File(dir, "$digits.wav")

    private fun load(): List<ContactGreeting> = runCatching {
        val arr = JSONArray(prefs.getString(KEY, "[]"))
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                add(ContactGreeting(o.getString("digits"), o.optString("number"), o.optString("name").ifBlank { null }))
            }
        }
    }.getOrDefault(emptyList())

    private fun persist(list: List<ContactGreeting>) {
        val arr = JSONArray()
        list.forEach { g -> arr.put(JSONObject().put("digits", g.digits).put("number", g.number).put("name", g.name ?: "")) }
        prefs.edit().putString(KEY, arr.toString()).apply()
        _state.value = list
    }

    /** Adds the contact to the list (call once, before recording/uploading their greeting file). */
    fun upsert(number: String, name: String?) {
        val digits = digitsTail(number)
        if (digits.isEmpty()) return
        val list = _state.value.filterNot { it.digits == digits } + ContactGreeting(digits, number, name)
        persist(list)
    }

    fun remove(digits: String) {
        file(digits).delete()
        persist(_state.value.filterNot { it.digits == digits })
    }

    /** digits -> wav path relative to the engine's dataDir, for config.json. Only entries with a saved file play. */
    fun configJson(): JSONObject = JSONObject().apply {
        _state.value.forEach { g -> if (file(g.digits).exists()) put(g.digits, "greetings/${g.digits}.wav") }
    }

    companion object {
        private const val KEY = "list"

        /** Same normalization Engine#digitsTail uses, so a number matches on both sides. */
        fun digitsTail(s: String): String {
            val d = s.filter { it.isDigit() }
            return if (d.length > 10) d.takeLast(10) else d
        }
    }
}
