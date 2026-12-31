package dev.afterbeep.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AppSettings(
    val enabled: Boolean = true,
    val ringSeconds: Int = 15,
    val maxSeconds: Int = 120,
    val silenceLocal: Boolean = true,
    val starredRingThrough: Boolean = false,
    val autoStart: Boolean = true,
    val paired: Boolean = false,
    val onboarded: Boolean = false,
    /** True after a successful start until the user taps Stop — lets us notice the engine dying. */
    val engineWanted: Boolean = false,
    val statusNotification: Boolean = true,
    /** Engine rejects every "Allow debugging?" prompt; new computers only via Wireless-debugging pairing code. */
    val lockDebugging: Boolean = true,
    val greetingText: String = DEFAULT_GREETING,

    // ---- unknown callers (a number that isn't in this phone's contacts and has no custom greeting)
    val unknownGreetingText: String = DEFAULT_UNKNOWN_GREETING,
    /** Seconds; 0 means "use Longest message" above. */
    val unknownMaxSeconds: Int = 0,

    // ---- Do Not Disturb: answers every call instantly (no ringing) with one chosen task's audio
    val dndEnabled: Boolean = false,
    val dndTaskId: String? = null,

    // ---- speech-to-text
    val transcribeEnabled: Boolean = true,
) {
    companion object {
        const val DEFAULT_GREETING =
            "Hi, you've reached me. I can't take your call right now, but leave a message after the beep and I'll get back to you."
        const val DEFAULT_UNKNOWN_GREETING =
            "Hi, you've reached me. I don't recognize this number, so please say who's calling and leave a short message after the beep."
    }
}

class SettingsStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("afterbeep", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppSettings> = _state.asStateFlow()

    private fun load() = AppSettings(
        enabled = prefs.getBoolean("enabled", true),
        ringSeconds = prefs.getInt("ringSeconds", 15),
        maxSeconds = prefs.getInt("maxSeconds", 120),
        silenceLocal = prefs.getBoolean("silenceLocal", true),
        starredRingThrough = prefs.getBoolean("starredRingThrough", false),
        autoStart = prefs.getBoolean("autoStart", true),
        paired = prefs.getBoolean("paired", false),
        onboarded = prefs.getBoolean("onboarded", false),
        engineWanted = prefs.getBoolean("engineWanted", false),
        statusNotification = prefs.getBoolean("statusNotification", true),
        lockDebugging = prefs.getBoolean("lockDebugging", true),
        greetingText = prefs.getString("greetingText", AppSettings.DEFAULT_GREETING) ?: AppSettings.DEFAULT_GREETING,
        unknownGreetingText = prefs.getString("unknownGreetingText", AppSettings.DEFAULT_UNKNOWN_GREETING) ?: AppSettings.DEFAULT_UNKNOWN_GREETING,
        unknownMaxSeconds = prefs.getInt("unknownMaxSeconds", 0),
        dndEnabled = prefs.getBoolean("dndEnabled", false),
        dndTaskId = prefs.getString("dndTaskId", null)?.ifBlank { null },
        transcribeEnabled = prefs.getBoolean("transcribeEnabled", true),
    )

    fun update(block: (AppSettings) -> AppSettings) {
        val s = block(_state.value)
        prefs.edit()
            .putBoolean("enabled", s.enabled)
            .putInt("ringSeconds", s.ringSeconds)
            .putInt("maxSeconds", s.maxSeconds)
            .putBoolean("silenceLocal", s.silenceLocal)
            .putBoolean("starredRingThrough", s.starredRingThrough)
            .putBoolean("autoStart", s.autoStart)
            .putBoolean("paired", s.paired)
            .putBoolean("onboarded", s.onboarded)
            .putBoolean("engineWanted", s.engineWanted)
            .putBoolean("statusNotification", s.statusNotification)
            .putBoolean("lockDebugging", s.lockDebugging)
            .putString("greetingText", s.greetingText)
            .putString("unknownGreetingText", s.unknownGreetingText)
            .putInt("unknownMaxSeconds", s.unknownMaxSeconds)
            .putBoolean("dndEnabled", s.dndEnabled)
            .putString("dndTaskId", s.dndTaskId ?: "")
            .putBoolean("transcribeEnabled", s.transcribeEnabled)
            .apply()
        _state.value = s
    }
}
