package uz.darkmora.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.mutableStateOf
import java.util.UUID
import kotlin.reflect.KProperty

enum class MotionStyle { SLIDE, DEPTH, CUBE, FADE, NONE }

/**
 * User preferences as Compose state: a change is saved and redraws the screens that use it.
 * [init] runs in the Application, before the first screen is shown.
 */
object AppSettings {
    private const val PREFS_NAME = "darkmora_settings"
    private const val KEY_PARTY_ROOM = "party_room"
    private const val KEY_PARTY_ID = "party_client_id"

    private var prefs: SharedPreferences? = null
    private val all = mutableListOf<Pref<*>>()

    class Pref<T : Any>(val key: String, private val default: T) {
        private val state = mutableStateOf(default)

        init {
            all.add(this)
        }

        operator fun getValue(thisRef: Any?, property: KProperty<*>): T = state.value

        operator fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            state.value = value
            val editor = prefs?.edit() ?: return
            when (value) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Float -> editor.putFloat(key, value)
            }
            editor.apply()
        }

        @Suppress("UNCHECKED_CAST")
        fun load(p: SharedPreferences) {
            state.value = when (val d: Any = default) {
                is Boolean -> p.getBoolean(key, d) as T
                is Int -> p.getInt(key, d) as T
                is Float -> p.getFloat(key, d) as T
                else -> default
            }
        }

        fun reset() {
            state.value = default
        }
    }

    // Appearance
    private var motionIndex by Pref("motion_style", 0)
    var motionSpeed by Pref("motion_speed", 1) // 0 = fast, 1 = normal, 2 = slow
    var accentIndex by Pref("accent", 0)
    var pureBlack by Pref("pure_black", false)
    var showIntro by Pref("show_intro", true)

    // Player
    var resumePlayback by Pref("resume_playback", true)
    var autoNext by Pref("auto_next", true)
    var autoSkipIntro by Pref("auto_skip_intro", false)
    var autoSkipOutro by Pref("auto_skip_outro", false)
    var autoPip by Pref("auto_pip", false)
    var doubleTapSeconds by Pref("double_tap_seconds", 10)
    var defaultSpeed by Pref("default_speed", 1.0f)

    // Watch party chat
    var chatVoiceAutoPlay by Pref("chat_voice_autoplay", true)
    var chatBanners by Pref("chat_banners", true)

    // Downloads
    var downloadWifiOnly by Pref("download_wifi_only", false)

    var motion: MotionStyle
        get() = MotionStyle.entries.getOrElse(motionIndex) { MotionStyle.SLIDE }
        set(value) {
            motionIndex = value.ordinal
        }

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        all.forEach { it.load(p) }
        prefs = p
    }

    fun resetAll() {
        val editor = prefs?.edit() ?: return
        all.forEach {
            it.reset()
            editor.remove(it.key)
        }
        editor.apply()
    }

    fun newPartyClientId(): String =
        "and_" + UUID.randomUUID().toString().replace("-", "").take(20)

    /**
     * The server recognises the host by client id and shows ids to everyone in the room. So each
     * room gets its own id, and the last one is kept to let the host come back as the host.
     */
    fun partyClientId(room: String): String {
        val p = prefs
        val saved = p?.getString(KEY_PARTY_ID, null)
        if (saved != null && p.getString(KEY_PARTY_ROOM, null) == room) return saved
        return newPartyClientId().also { rememberParty(room, it) }
    }

    fun rememberParty(room: String, clientId: String) {
        prefs?.edit()?.putString(KEY_PARTY_ROOM, room)?.putString(KEY_PARTY_ID, clientId)?.apply()
    }
}
