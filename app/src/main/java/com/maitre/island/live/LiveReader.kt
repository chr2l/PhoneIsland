package com.maitre.island.live

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

/**
 * Transforme une notification « en cours » (appel, minuteur, Maps, Uber, téléchargement…)
 * en activité à afficher dans la pilule. Tout passe par l'accès aux notifications déjà accordé.
 */
object LiveReader {

    private val CLOCKS = setOf(
        "com.google.android.deskclock", "com.android.deskclock", "com.nothing.deskclock",
        "com.sec.android.app.clockpackage", "com.oneplus.deskclock", "com.coloros.alarmclock",
    )
    private val NAVIGATION = setOf(
        "com.google.android.apps.maps", "com.waze", "com.here.app.maps",
        "net.osmand", "net.osmand.plus", "com.sygic.aura", "com.mapswithme.maps.pro", "app.organicmaps",
    )
    private val RIDES = setOf(
        "com.ubercab", "com.ubercab.eats", "com.deliveroo.orderapp", "ee.mtakso.client",
        "com.bolt.deliveryclient", "com.heetch", "taxi.android.client", "com.glovo",
        "com.lyft.android", "com.dd.doordash", "com.justeat.app.fr", "com.ubercab.driver",
    )

    private val ANSWER = Regex("r[ée]pondre|d[ée]crocher|accepter|answer|accept", RegexOption.IGNORE_CASE)
    private val DECLINE = Regex("refuser|raccrocher|terminer|ignorer|decline|reject|hang ?up|\\bend\\b", RegexOption.IGNORE_CASE)
    private val DISTANCE = Regex("""\d+(?:[.,]\d+)?\s?(?:km|m|mi|ft)\b""", RegexOption.IGNORE_CASE)
    private val MINUTES = Regex("""\d+\s?(?:min|mn)\b|\d{1,2}[:h]\d{2}""", RegexOption.IGNORE_CASE)
    private val CLOCK_TIME = Regex("""\d{1,2}:\d{2}(?::\d{2})?""")
    private val TIMER_WORDS = Regex("minuteur|timer|restant|remaining", RegexOption.IGNORE_CASE)

    /** Début d'un appel en cours quand l'appli ne donne pas de chrono. */
    private val firstSeen = HashMap<String, Long>()

    fun onPosted(ctx: Context, sbn: StatusBarNotification) {
        val a = runCatching { read(ctx, sbn) }.getOrNull()
        if (a != null) LiveRepository.put(a) else onRemoved(sbn.key)
    }

    fun onRemoved(key: String) {
        synchronized(firstSeen) { firstSeen.remove(key) }
        LiveRepository.remove(key)
    }

    private fun read(ctx: Context, sbn: StatusBarNotification): LiveActivity? {
        val a = readRaw(ctx, sbn) ?: return null
        return if (a.image != null && !LiveFeature.of(a.kind).showImage(ctx)) a.copy(image = null) else a
    }

    private fun readRaw(ctx: Context, sbn: StatusBarNotification): LiveActivity? {
        val pkg = sbn.packageName
        if (pkg == ctx.packageName) return null
        val n = sbn.notification
        val ex = n.extras
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (ex.containsKey(Notification.EXTRA_MEDIA_SESSION)) return null // la musique a déjà son affichage

        val ongoing = n.flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = (ex.getCharSequence(Notification.EXTRA_TEXT) ?: ex.getCharSequence(Notification.EXTRA_SUB_TEXT))
            ?.toString().orEmpty().trim()
        val template = ex.getString(Notification.EXTRA_TEMPLATE).orEmpty()
        val chrono = ex.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER)
        val countDown = ex.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN)
        val max = ex.getInt(Notification.EXTRA_PROGRESS_MAX)
        val indeterminate = ex.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)
        val hasProgress = max > 0 || indeterminate
        val progress = if (max > 0) ex.getInt(Notification.EXTRA_PROGRESS).toFloat() / max else -1f
        val base = LiveActivity(sbn.key, LiveKind.Download, pkg, title, text, open = n.contentIntent)

        val isCall = n.category == Notification.CATEGORY_CALL || template.endsWith("\$CallStyle")
        return when {
            isCall && (ongoing || n.fullScreenIntent != null) ->
                if (LiveFeature.Calls.isOn(ctx)) call(ctx, sbn, base, chrono) else null

            n.category == Notification.CATEGORY_ALARM && (ongoing || n.fullScreenIntent != null) ->
                if (LiveFeature.Alarms.isOn(ctx)) {
                    base.copy(kind = LiveKind.Alarm, ringing = true, actions = actions(n), short = CLOCK_TIME.find("$title $text")?.value.orEmpty())
                } else null

            ongoing && isClock(pkg, n) ->
                if (LiveFeature.Timers.isOn(ctx)) {
                    val timer = countDown || TIMER_WORDS.containsMatchIn("$title $text")
                    base.copy(
                        kind = if (timer) LiveKind.Timer else LiveKind.Stopwatch,
                        chronoBase = if (chrono) n.`when` else null,
                        countDown = countDown,
                        short = CLOCK_TIME.find("$title $text")?.value.orEmpty(),
                        actions = actions(n),
                    )
                } else null

            ongoing && (n.category == Notification.CATEGORY_NAVIGATION || pkg in NAVIGATION) ->
                if (LiveFeature.Navigation.isOn(ctx)) {
                    base.copy(
                        kind = LiveKind.Navigation,
                        short = (DISTANCE.find(title) ?: DISTANCE.find(text))?.value.orEmpty(),
                        image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
                    )
                } else null

            pkg in RIDES && (ongoing || hasProgress) ->
                if (LiveFeature.Rides.isOn(ctx)) {
                    base.copy(
                        kind = LiveKind.Ride,
                        short = (MINUTES.find(title) ?: MINUTES.find(text))?.value.orEmpty(),
                        progress = if (max > 0) progress else null,
                        image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
                    )
                } else null

            ongoing && hasProgress ->
                if (LiveFeature.Downloads.isOn(ctx)) {
                    base.copy(kind = LiveKind.Download, progress = progress, actions = actions(n).take(1))
                } else null

            else -> null
        }
    }

    private fun call(ctx: Context, sbn: StatusBarNotification, base: LiveActivity, chrono: Boolean): LiveActivity {
        val n = sbn.notification
        val ex = n.extras
        // CallStyle (Android 12+) : type d'appel, contact et boutons prêts à l'emploi.
        val type = ex.getInt("android.callType", 0) // 1 entrant, 2 en cours, 3 filtrage
        @Suppress("DEPRECATION")
        val person = runCatching { ex.getParcelable<Person>("android.callPerson") }.getOrNull()
        val ringing = when (type) {
            1, 3 -> true
            2 -> false
            else -> !chrono && n.fullScreenIntent != null
        }
        @Suppress("DEPRECATION")
        val answer = runCatching { ex.getParcelable<PendingIntent>("android.answerIntent") }.getOrNull()
            ?: actionMatching(n, ANSWER)
        @Suppress("DEPRECATION")
        val decline = runCatching {
            ex.getParcelable<PendingIntent>(if (ringing) "android.declineIntent" else "android.hangUpIntent")
                ?: ex.getParcelable<PendingIntent>("android.hangUpIntent")
        }.getOrNull() ?: actionMatching(n, DECLINE)

        val start = when {
            ringing -> null
            chrono -> n.`when`
            else -> synchronized(firstSeen) { firstSeen.getOrPut(sbn.key) { System.currentTimeMillis() } }
        }
        val image = runCatching { (person?.icon ?: n.getLargeIcon())?.loadDrawable(ctx)?.small() }.getOrNull()
        return base.copy(
            kind = LiveKind.Call,
            title = person?.name?.toString()?.takeIf { it.isNotBlank() } ?: base.title.ifEmpty { "Appel" },
            text = base.text.ifEmpty { if (ringing) "Appel entrant" else "Appel en cours" },
            image = image,
            ringing = ringing,
            chronoBase = start,
            answer = if (ringing) answer else null,
            decline = decline,
        )
    }

    private fun isClock(pkg: String, n: Notification) =
        pkg in CLOCKS || pkg.contains("clock", ignoreCase = true) || n.category == "stopwatch"

    private fun actions(n: Notification): List<LiveAction> =
        n.actions.orEmpty().mapNotNull { a ->
            val label = a.title?.toString()?.trim().orEmpty()
            if (label.isEmpty() || a.actionIntent == null) null else LiveAction(label, a.actionIntent)
        }.take(2)

    private fun actionMatching(n: Notification, re: Regex): PendingIntent? =
        n.actions.orEmpty().firstOrNull { it.title != null && re.containsMatchIn(it.title) }?.actionIntent

    private fun Drawable.small(): Bitmap = toBitmap(96, 96, Bitmap.Config.ARGB_8888)
}
