package uz.darkmora.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken

data class WatchEntry(
    val slug: String = "",
    val ep: Int = 1,
    val title: String = "",
    val poster: String = "",
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val updatedAt: Long = 0L
) {
    val fraction: Float
        get() = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f

    /** The last minute and a half is credits, so the episode counts as watched. */
    val isFinished: Boolean
        get() = durationMs > 0L && durationMs - positionMs < 90_000L
}

/** Where the user stopped in each episode. Kept on the device, newest first. */
object WatchProgress {
    private const val PREFS_NAME = "darkmora_progress"
    private const val KEY = "entries_v1"
    private const val MAX_ENTRIES = 200
    private const val MIN_POSITION_MS = 15_000L

    private val gson = Gson()
    private var prefs: SharedPreferences? = null

    var entries by mutableStateOf<List<WatchEntry>>(emptyList())
        private set

    fun init(context: Context) {
        if (prefs != null) return
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = p
        entries = try {
            val type = object : TypeToken<List<WatchEntry>>() {}.type
            gson.fromJson<List<WatchEntry>>(p.getString(KEY, null) ?: "[]", type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(slug: String, ep: Int, title: String, poster: String, positionMs: Long, durationMs: Long) {
        if (slug.isBlank() || durationMs <= 0L || positionMs < MIN_POSITION_MS) return
        val old = entries.firstOrNull { it.slug == slug && it.ep == ep }
        val entry = WatchEntry(
            slug = slug,
            ep = ep,
            title = title.ifBlank { old?.title.orEmpty() },
            poster = poster.ifBlank { old?.poster.orEmpty() },
            positionMs = positionMs.coerceAtMost(durationMs),
            durationMs = durationMs,
            updatedAt = System.currentTimeMillis()
        )
        store((listOf(entry) + entries.filterNot { it.slug == slug && it.ep == ep }).take(MAX_ENTRIES))
    }

    /** Start position for an episode, or 0 when it is new or already watched to the end. */
    fun resumePosition(slug: String, ep: Int): Long {
        val e = entries.firstOrNull { it.slug == slug && it.ep == ep } ?: return 0L
        return if (e.isFinished) 0L else e.positionMs
    }

    /** One entry per anime: its most recent episode, if that one is not finished. */
    fun continueWatching(): List<WatchEntry> =
        entries.distinctBy { it.slug }.filter { !it.isFinished }.take(12)

    fun remove(slug: String) = store(entries.filterNot { it.slug == slug })

    fun clear() = store(emptyList())

    private fun store(list: List<WatchEntry>) {
        entries = list
        prefs?.edit()?.putString(KEY, gson.toJson(list))?.apply()
    }
}
