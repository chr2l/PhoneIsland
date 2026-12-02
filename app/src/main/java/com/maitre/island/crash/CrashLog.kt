package com.maitre.island.crash

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Un incident : plantage, arrêt par Android, blocage… */
data class Incident(val time: Long, val title: String, val details: String)

/**
 * Journal des plantages, gardé seulement sur le téléphone (aucun envoi automatique).
 * - plantage Kotlin/Java : attrapé au vol (UncaughtExceptionHandler), avec la trace ;
 * - arrêts par Android (mémoire, blocage ANR, plantage natif…) : lus au démarrage
 *   dans l'historique d'Android (ApplicationExitInfo, Android 11+) ;
 * - service de l'île coupé sans passer par sa fin normale : repéré au redémarrage.
 */
object CrashLog {
    private const val FILE = "incidents.json"
    private const val PREFS = "crash_log"
    private const val MAX = 40
    private const val MAX_DETAILS = 6000

    private val _incidents = MutableStateFlow<List<Incident>>(emptyList())
    val incidents: StateFlow<List<Incident>> = _incidents

    /** Nombre d'incidents pas encore vus dans Réglages. */
    private val _unseen = MutableStateFlow(0)
    val unseen: StateFlow<Int> = _unseen

    private lateinit var app: Context

    /** À appeler au tout début du processus (IslandApp). */
    fun install(context: Context) {
        app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { add(Incident(System.currentTimeMillis(), crashTitle(thread), stack(error))) }
            previous?.uncaughtException(thread, error)
        }
        runCatching { readExitReasons() }
        refresh()
    }

    // --- Service de l'île ---------------------------------------------------------------

    /** L'île démarre. Si elle tournait déjà sans s'être arrêtée proprement, on le note. */
    fun serviceStarted(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("service_running", false) && !p.getBoolean("exit_found", false)) {
            add(
                Incident(
                    System.currentTimeMillis(),
                    "L'île s'est arrêtée sans prévenir",
                    "Le service de l'île a redémarré sans être passé par sa fin normale. " +
                        "Android l'a sans doute coupé (économie de batterie ou mémoire).",
                ),
            )
        }
        p.edit().putBoolean("service_running", true).putBoolean("exit_found", false).apply()
    }

    /** Fin normale du service (désactivé dans l'accessibilité, mise à jour…). */
    fun serviceStopped(context: Context) {
        prefs(context).edit().putBoolean("service_running", false).apply()
    }

    /** Événement à noter (ex. lecture des notifications coupée). */
    fun note(context: Context, title: String, details: String) {
        if (!::app.isInitialized) app = context.applicationContext
        add(Incident(System.currentTimeMillis(), title, details))
    }

    // --- Lecture / partage -------------------------------------------------------------

    fun markSeen() {
        if (!::app.isInitialized) return
        prefs(app).edit().putLong("seen", System.currentTimeMillis()).apply()
        _unseen.value = 0
    }

    fun clear() {
        if (!::app.isInitialized) return
        File(app.filesDir, FILE).delete()
        refresh()
    }

    /** Texte complet à partager (Claude, e-mail…), avec le téléphone et la version. */
    fun report(context: Context): String {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
        val head = "Island $version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
        val body = _incidents.value.joinToString("\n\n") { "[${format(it.time)}] ${it.title}\n${it.details}" }
        return "Rapport de plantage Island\n$head\n\n$body"
    }

    fun format(time: Long): String = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(time))

    // --- Interne -----------------------------------------------------------------------

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun crashTitle(thread: Thread) =
        if (thread.name == "main") "Plantage de l'île" else "Plantage de l'île (tâche « ${thread.name} »)"

    private fun stack(error: Throwable): String {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        return sw.toString().take(MAX_DETAILS)
    }

    /** Arrêts notés par Android depuis la dernière lecture. */
    private fun readExitReasons() {
        val p = prefs(app)
        val last = p.getLong("exit_scan", 0L)
        val am = app.getSystemService(ActivityManager::class.java) ?: return
        val infos = am.getHistoricalProcessExitReasons(app.packageName, 0, 10).filter { it.timestamp > last }
        if (infos.isEmpty()) return
        // Android connaît la raison de l'arrêt (normale ou non) : pas besoin de l'alerte « sans prévenir ».
        // Première lecture : on ne remonte pas tout l'historique, on prend seulement le repère.
        if (last != 0L) {
            infos.sortedBy { it.timestamp }.forEach { info ->
                val title = exitTitle(info) ?: return@forEach
                add(Incident(info.timestamp, title, exitDetails(info)), refreshAfter = false)
            }
        }
        p.edit().putLong("exit_scan", infos.maxOf { it.timestamp }).putBoolean("exit_found", true).apply()
    }

    /** Titre en français, ou null pour les arrêts normaux (mise à jour, arrêt forcé par toi…). */
    private fun exitTitle(info: ApplicationExitInfo): String? = when (info.reason) {
        ApplicationExitInfo.REASON_ANR -> "L'île s'est bloquée (Android l'a fermée)"
        ApplicationExitInfo.REASON_CRASH_NATIVE -> "Plantage interne (code natif)"
        ApplicationExitInfo.REASON_LOW_MEMORY -> "Coupée par Android : mémoire pleine"
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "Coupée par Android : trop de ressources utilisées"
        ApplicationExitInfo.REASON_SIGNALED -> "Coupée par Android"
        ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "L'île n'a pas pu démarrer"
        ApplicationExitInfo.REASON_OTHER, ApplicationExitInfo.REASON_UNKNOWN -> "Arrêt inattendu"
        14 /* REASON_FREEZER, Android 13 */ -> "Coupée par Android (appli gelée)"
        // Plantage Kotlin/Java : déjà noté avec sa trace par le gestionnaire. Les autres sont normaux.
        else -> null
    }

    private fun exitDetails(info: ApplicationExitInfo): String {
        val base = buildString {
            append("Raison Android : ${info.reason}")
            info.description?.takeIf { it.isNotBlank() }?.let { append(" · $it") }
            append(" · importance ${info.importance}")
            append(" · mémoire ${info.pss / 1024} Mo")
        }
        val trace = if (info.reason == ApplicationExitInfo.REASON_ANR) {
            runCatching { info.traceInputStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
        } else null
        return if (trace.isNullOrBlank()) base else (base + "\n" + trace).take(MAX_DETAILS)
    }

    @Synchronized
    private fun add(incident: Incident, refreshAfter: Boolean = true) {
        val list = (load() + incident).sortedBy { it.time }.takeLast(MAX)
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("t", it.time).put("title", it.title).put("d", it.details)) }
        File(app.filesDir, FILE).writeText(arr.toString())
        if (refreshAfter) refresh()
    }

    private fun load(): List<Incident> = runCatching {
        val f = File(app.filesDir, FILE)
        if (!f.exists()) return emptyList()
        val arr = JSONArray(f.readText())
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Incident(o.getLong("t"), o.getString("title"), o.optString("d"))
        }
    }.getOrDefault(emptyList())

    private fun refresh() {
        val list = load()
        val seen = prefs(app).getLong("seen", 0L)
        _incidents.value = list.reversed()
        _unseen.value = list.count { it.time > seen }
    }
}
