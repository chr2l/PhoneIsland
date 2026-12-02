package com.maitre.island.history

import android.app.Notification
import android.content.Context
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Une notification gardée dans l'historique. */
data class HistoryEntry(val time: Long, val packageName: String, val app: String, val title: String, val text: String)

/**
 * Historique des notifications reçues, gardé uniquement sur le téléphone
 * (un petit fichier dans le dossier privé de l'appli, jamais envoyé ailleurs).
 * On garde les 300 dernières.
 */
object NotificationHistory {
    private const val MAX = 300
    private const val FILE = "history.json"

    private val _entries = MutableStateFlow<List<HistoryEntry>>(emptyList())
    /** Du plus récent au plus ancien. */
    val entries: StateFlow<List<HistoryEntry>> = _entries

    private var loaded = false
    private val lastText = HashMap<String, String>()

    fun isOn(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE).getBoolean("history_on", true)
    fun setOn(c: Context, on: Boolean) {
        c.getSharedPreferences("island", Context.MODE_PRIVATE).edit().putBoolean("history_on", on).apply()
        if (!on) clear(c)
    }

    @Synchronized
    fun load(c: Context) {
        if (loaded) return
        loaded = true
        _entries.value = runCatching {
            val arr = JSONArray(File(c.filesDir, FILE).readText())
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                HistoryEntry(o.getLong("t"), o.getString("p"), o.optString("a"), o.optString("ti"), o.optString("tx"))
            }
        }.getOrDefault(emptyList())
    }

    /** Appelé pour chaque notification reçue. Ignore les notifications permanentes, les résumés et la musique. */
    fun record(c: Context, sbn: StatusBarNotification) {
        if (!isOn(c) || sbn.packageName == c.packageName) return
        val n = sbn.notification
        if (n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or Notification.FLAG_GROUP_SUMMARY) != 0) return
        if (n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)) return
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: n.extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty().trim()
        if (title.isEmpty() && text.isEmpty()) return
        // Une même notification mise à jour sans changer de texte : on ne la garde qu'une fois.
        synchronized(lastText) {
            if (lastText[sbn.key] == "$title|$text") return
            lastText[sbn.key] = "$title|$text"
            if (lastText.size > 500) lastText.clear()
        }
        val pm = c.packageManager
        val app = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        add(c, HistoryEntry(sbn.postTime, sbn.packageName, app, title, text))
    }

    @Synchronized
    private fun add(c: Context, e: HistoryEntry) {
        load(c)
        _entries.value = (listOf(e) + _entries.value).take(MAX)
        save(c)
    }

    @Synchronized
    fun clear(c: Context) {
        _entries.value = emptyList()
        runCatching { File(c.filesDir, FILE).delete() }
    }

    private fun save(c: Context) = runCatching {
        val arr = JSONArray()
        _entries.value.forEach { e ->
            arr.put(JSONObject().put("t", e.time).put("p", e.packageName).put("a", e.app).put("ti", e.title).put("tx", e.text))
        }
        val tmp = File(c.filesDir, "$FILE.tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(File(c.filesDir, FILE))
    }
}
