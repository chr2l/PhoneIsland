package com.maitre.island.live

import android.app.Notification
import android.content.Context
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.widget.Chronometer
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.RemoteViews
import android.widget.TextView
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Ce qu'on a compris d'une notification de séance (Hevy, Strong, JEFIT…). Tout est facultatif. */
data class WorkoutInfo(
    val exercise: String = "",
    val setNo: Int? = null,
    val setTotal: Int? = null,
    val exerciseNo: Int? = null,
    val exerciseTotal: Int? = null,
    /** Répétitions prévues pour la série (prochaine série si on est en repos). */
    val reps: String = "",
    /** Poids avec son unité : « 60 kg ». */
    val weight: String = "",
    /** Fin du repos (heure murale), si un minuteur de repos tourne. */
    val restEnd: Long? = null,
    /** Début de la séance (heure murale), si l'appli donne la durée. */
    val workoutStart: Long? = null,
    /** 0..1 : avancée de la séance (barre de l'appli, ou exercices / séries faits). */
    val progress: Float? = null,
    val complete: LiveAction? = null,
    val skip: LiveAction? = null,
    val minus: LiveAction? = null,
    val plus: LiveAction? = null,
) {
    /** « 8 × 60 kg », « 8 rép. », « 60 kg » ou vide. */
    val repsWeight: String get() = when {
        reps.isNotEmpty() && weight.isNotEmpty() -> "$reps × $weight"
        reps.isNotEmpty() -> "$reps rép."
        else -> weight
    }

    /** « 2/4 » (série de l'exercice) ou « S2 ». */
    val setShort: String get() = when {
        setNo != null && setTotal != null -> "$setNo/$setTotal"
        setNo != null -> "S$setNo"
        else -> ""
    }

    /** Avancée de la séance en texte court : « 3/7 » exercices ou « 45 % ». */
    val sessionShort: String get() = when {
        exerciseNo != null && exerciseTotal != null -> "$exerciseNo/$exerciseTotal"
        progress != null -> "${(progress * 100).toInt()} %"
        else -> ""
    }
}

/**
 * Lit une notification d'appli de musculation, quelle que soit sa forme :
 * textes classiques, mais aussi vue personnalisée (Hevy, Strong… dessinent souvent leur propre notification).
 * Dans ce cas on « déplie » la vue en mémoire pour lire ses textes, ses chronos et ses boutons.
 */
object WorkoutParser {

    private val REST = Regex("repos|rest\\b|resting|récup|recup|pause", RegexOption.IGNORE_CASE)
    private val TIME = Regex("""(?<![\d:])(?:(\d{1,2}):)?(\d{1,2}):(\d{2})(?![\d:])""")
    private val SET_OF = Regex("""(?:s[ée]rie|serie|set)\s*n?[°º]?\s*(\d{1,2})\s*(?:/|of|sur|de|on)\s*(\d{1,2})""", RegexOption.IGNORE_CASE)
    private val SET_OF2 = Regex("""(\d{1,2})\s*(?:/|of|sur|de)\s*(\d{1,2})\s*(?:s[ée]ries?|sets?)""", RegexOption.IGNORE_CASE)
    private val SET_ONE = Regex("""(?:s[ée]rie|serie|set)\s*n?[°º]?\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE)
    private val EXO_OF = Regex("""(?:exercices?|exercises?|exo)\s*(\d{1,2})\s*(?:/|of|sur|de)\s*(\d{1,2})""", RegexOption.IGNORE_CASE)
    private const val NUM = """\d+(?:[.,]\d+)?"""
    private const val UNIT = """(?:kg|lbs?|lb)\b"""
    private val W_X_R = Regex("""($NUM)\s*($UNIT)\s*[x×*]\s*(\d{1,3})""", RegexOption.IGNORE_CASE)
    private val R_X_W = Regex("""(\d{1,3})\s*(?:reps?|r[ée]p(?:s|\.|étitions?)?)?\s*[x×*@]\s*($NUM)\s*($UNIT)""", RegexOption.IGNORE_CASE)
    private val WEIGHT = Regex("""($NUM)\s*($UNIT)""", RegexOption.IGNORE_CASE)
    private val REPS = Regex("""(\d{1,3})\s*(?:reps?|r[ée]p(?:s|\.|étitions?)?)\b""", RegexOption.IGNORE_CASE)

    private val COMPLETE = Regex("complete|compl[ée]ter|termin|valid|done|fini|log\\b|check|mark|✓|✔|next set|série suivante", RegexOption.IGNORE_CASE)
    private val SKIP = Regex("skip|passer|ignorer|sauter", RegexOption.IGNORE_CASE)
    private val MINUS = Regex("^\\s*[-−–]\\s*\\d+|minus|moins|decrease|remove", RegexOption.IGNORE_CASE)
    private val PLUS = Regex("^\\s*\\+\\s*\\d+|plus|increase|add", RegexOption.IGNORE_CASE)
    private val GENERIC = Regex("^(workout|séance|seance|entraînement|training|rest|repos|hevy|strong|jefit|en cours|in progress)\\b", RegexOption.IGNORE_CASE)

    private data class Clock(val wall: Long, val down: Boolean)
    private data class Button(val label: String, val action: LiveAction)

    private class Scan {
        val texts = ArrayList<String>()
        val clocks = ArrayList<Clock>()
        val buttons = ArrayList<Button>()
        var progress: Float? = null
    }

    private val _lastDump = MutableStateFlow("")
    /** Ce que l'île a lu dans la dernière notification de sport (affiché dans la page ⚙, pour vérifier). */
    val lastDump: StateFlow<String> = _lastDump

    fun read(ctx: Context, n: Notification, appLabel: String): WorkoutInfo {
        val now = System.currentTimeMillis()
        val ex = n.extras
        val scan = Scan()
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        listOf(
            Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT,
            Notification.EXTRA_INFO_TEXT, Notification.EXTRA_SUMMARY_TEXT, Notification.EXTRA_TITLE_BIG,
        ).forEach { k -> ex.getCharSequence(k)?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(scan.texts::add) }
        ex.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { scan.texts += it.toString().trim() }
        if (ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)) {
            scan.clocks += Clock(n.`when`, ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN))
        }
        val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX)
        if (max > 0) scan.progress = ex.getInt(Notification.EXTRA_PROGRESS).toFloat() / max

        n.actions.orEmpty().forEach { a ->
            val label = a.title?.toString()?.trim().orEmpty()
            if (label.isNotEmpty() && a.actionIntent != null) scan.buttons += Button(label, LiveAction(label, a.actionIntent))
        }
        // Vue personnalisée : la grande d'abord (plus complète), puis la petite.
        @Suppress("DEPRECATION")
        listOf(n.bigContentView, n.contentView, n.headsUpContentView).forEach { rv -> inflate(ctx, rv)?.let { walk(it, scan) } }

        val texts = scan.texts.map { it.replace('\n', ' ').trim() }.filter { it.isNotEmpty() }.distinct()
        val all = texts.joinToString(" · ")

        // Repos : compte à rebours de l'appli, sinon un « 1:23 » à côté du mot repos.
        var restEnd = scan.clocks.firstOrNull { it.down }?.wall
        var workoutStart = scan.clocks.firstOrNull { !it.down }?.wall
        if (restEnd == null && REST.containsMatchIn(all)) {
            val t = texts.firstOrNull { REST.containsMatchIn(it) && TIME.containsMatchIn(it) }?.let { TIME.find(it) }
                ?: if (texts.count { TIME.containsMatchIn(it) } == 1) texts.firstNotNullOf { TIME.find(it) } else null
            if (t != null) restEnd = now + t.toMs()
        }
        if (workoutStart == null) {
            texts.firstOrNull { !REST.containsMatchIn(it) && TIME.containsMatchIn(it) }
                ?.let { TIME.find(it) }?.takeIf { restEnd == null || it.toMs() > 15 * 60_000L || it.groupValues[1].isNotEmpty() }
                ?.let { workoutStart = now - it.toMs() }
        }
        if (restEnd != null && restEnd <= now - 1000) restEnd = null

        val set = SET_OF.find(all) ?: SET_OF2.find(all)
        val exo = EXO_OF.find(all)
        var reps = ""
        var weight = ""
        W_X_R.find(all)?.let { weight = "${it.groupValues[1]} ${it.groupValues[2].lowercase()}"; reps = it.groupValues[3] }
            ?: R_X_W.find(all)?.let { reps = it.groupValues[1]; weight = "${it.groupValues[2]} ${it.groupValues[3].lowercase()}" }
        if (reps.isEmpty()) REPS.find(all)?.let { reps = it.groupValues[1] }
        if (weight.isEmpty()) WEIGHT.find(all)?.let { weight = "${it.groupValues[1]} ${it.groupValues[2].lowercase()}" }

        val exercise = (listOf(title) + texts).firstOrNull { isName(it, appLabel) }.orEmpty()
        val setNo = set?.groupValues?.get(1)?.toIntOrNull() ?: SET_ONE.find(all)?.groupValues?.get(1)?.toIntOrNull()
        val setTotal = set?.groupValues?.get(2)?.toIntOrNull()
        val exNo = exo?.groupValues?.get(1)?.toIntOrNull()
        val exTotal = exo?.groupValues?.get(2)?.toIntOrNull()
        val progress = scan.progress ?: if (exNo != null && exTotal != null && exTotal > 0) (exNo - 1).toFloat() / exTotal else null

        fun pick(re: Regex) = scan.buttons.firstOrNull { re.containsMatchIn(it.label) }?.action
        val info = WorkoutInfo(
            exercise = exercise, setNo = setNo, setTotal = setTotal, exerciseNo = exNo, exerciseTotal = exTotal,
            reps = reps, weight = weight, restEnd = restEnd, workoutStart = workoutStart, progress = progress,
            complete = pick(COMPLETE), skip = pick(SKIP), minus = pick(MINUS), plus = pick(PLUS),
        )
        _lastDump.value = dump(appLabel, texts, scan, info, now)
        return info
    }

    /**
     * Chrono d'une notification dessinée par l'appli (Horloge Google / Nothing, Hevy…) :
     * Android ne le signale pas dans les données classiques, il faut déplier la vue.
     * Renvoie (heure murale de fin ou de début, compte à rebours ?) et les textes trouvés.
     */
    fun viewClock(ctx: Context, n: Notification): Pair<Pair<Long, Boolean>?, List<String>> {
        val scan = Scan()
        @Suppress("DEPRECATION")
        listOf(n.contentView, n.bigContentView).forEach { rv -> inflate(ctx, rv)?.let { walk(it, scan) } }
        return scan.clocks.firstOrNull()?.let { it.wall to it.down } to scan.texts
    }

    /** Un « 4:59 » ou « 1:02:03 » trouvé dans un texte. */
    fun findTime(s: String): String? = TIME.find(s)?.value

    /** Un nom d'exercice : des lettres, pas trop long, pas un chrono ni un mot générique. */
    private fun isName(s: String, appLabel: String): Boolean {
        if (s.length !in 3..48 || !s.any { it.isLetter() }) return false
        if (s.equals(appLabel, ignoreCase = true) || GENERIC.containsMatchIn(s)) return false
        if (TIME.containsMatchIn(s) && s.count { it.isLetter() } < 4) return false
        if (SET_OF.matches(s) || SET_ONE.matches(s) || W_X_R.matches(s) || R_X_W.matches(s)) return false
        return s.count { it.isLetter() } >= s.count { it.isDigit() }
    }

    private fun MatchResult.toMs(): Long {
        val h = groupValues[1].toLongOrNull() ?: 0
        return ((h * 60 + groupValues[2].toLong()) * 60 + groupValues[3].toLong()) * 1000
    }

    private fun inflate(ctx: Context, rv: RemoteViews?): View? =
        if (rv == null) null else runCatching { rv.apply(ctx, FrameLayout(ctx)) }.getOrNull()

    private fun walk(v: View, scan: Scan) {
        if (v.visibility != View.VISIBLE) return
        when (v) {
            is Chronometer -> {
                val left = v.base - SystemClock.elapsedRealtime()
                val now = System.currentTimeMillis()
                scan.clocks += if (v.isCountDown) Clock(now + left, true) else Clock(now + left, false)
            }
            is TextView -> v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(scan.texts::add)
            is ProgressBar -> if (!v.isIndeterminate && v.max > 0 && scan.progress == null) scan.progress = v.progress.toFloat() / v.max
        }
        if (v.hasOnClickListeners()) {
            val label = buttonLabel(v)
            if (label.isNotEmpty()) scan.buttons += Button(label + " " + idName(v), LiveAction(label, null) { v.performClick() })
        }
        if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i), scan)
    }

    private fun buttonLabel(v: View): String {
        (v as? TextView)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        v.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { return it }
        if (v is ViewGroup) {
            val parts = ArrayList<String>()
            fun collect(x: View) {
                (x as? TextView)?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
                    ?: x.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let(parts::add)
                if (x is ViewGroup) for (i in 0 until x.childCount) collect(x.getChildAt(i))
            }
            collect(v)
            if (parts.isNotEmpty()) return parts.joinToString(" ").take(24)
        }
        return idName(v).replace('_', ' ')
    }

    /** Nom interne du bouton dans l'appli (ex. « complete_set_button »), souvent parlant. */
    private fun idName(v: View): String =
        if (v.id == View.NO_ID) "" else runCatching { v.resources.getResourceEntryName(v.id) }.getOrDefault("")

    private fun dump(app: String, texts: List<String>, scan: Scan, info: WorkoutInfo, now: Long): String = buildString {
        appendLine("Appli : $app")
        texts.forEach { appendLine("Texte : $it") }
        scan.clocks.forEach { appendLine("Chrono : " + if (it.down) "repos, fin dans ${(it.wall - now) / 1000} s" else "depuis ${(now - it.wall) / 1000} s") }
        scan.progress?.let { appendLine("Barre : ${(it * 100).toInt()} %") }
        scan.buttons.forEach { appendLine("Bouton : ${it.label.trim()}") }
        appendLine("—")
        appendLine("Compris : exercice « ${info.exercise} », série ${info.setShort.ifEmpty { "?" }}, ${info.repsWeight.ifEmpty { "reps/poids ?" }}")
        appendLine("Repos : " + (info.restEnd?.let { "${(it - now) / 1000} s" } ?: "aucun") + " · Valider : " + (if (info.complete != null) "oui" else "non"))
    }.trim()
}
