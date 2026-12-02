package com.maitre.island.live

import com.maitre.island.demo.IslandDemo

import android.app.Notification
import android.app.PendingIntent
import android.app.Person
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import androidx.core.graphics.drawable.toBitmap

/**
 * Transforme une notification « en cours » (appel, minuteur, Maps, Uber, téléchargement…)
 * (et quelques notifications passagères : réponse d'IA prête, commande drive prête)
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

    /** Applis de musculation connues ; les autres sont reconnues à leur nom (gym, workout…). */
    private val WORKOUT = setOf(
        "com.hevy", "io.strongapp.strong", "je.fit", "com.github.jamesgay.fitnotes", "com.fitbod.fitbod",
        "com.boostcamp.app", "com.gymshark.training", "app.liftosaur", "com.stronglifts.app",
        "com.strava", "com.runtastic.android", "com.nike.plusgps", "com.adidas.app", "com.decathlon.coach",
        "com.freeletics.lite", "com.basic.fit", "com.fitnesspark.app",
    )
    private val WORKOUT_HINT = Regex("hevy|strong|workout|gym|lift|musc|fitness|training|strava|runtastic", RegexOption.IGNORE_CASE)
    private val REST_WORDS = Regex("repos|rest|récup|recup", RegexOption.IGNORE_CASE)

    /** Assistants IA, chacun avec son interrupteur. */
    private val AI = mapOf(
        "com.anthropic.claude" to LiveFeature.Claude,
        "com.openai.chatgpt" to LiveFeature.ChatGpt,
        "com.google.android.apps.bard" to LiveFeature.Gemini,
        "com.microsoft.copilot" to LiveFeature.OtherAi,
        "ai.perplexity.app.android" to LiveFeature.OtherAi,
        "ai.mistral.chat" to LiveFeature.OtherAi,
        "com.deepseek.chat" to LiveFeature.OtherAi,
        "ai.x.grok" to LiveFeature.OtherAi,
        "com.facebook.stella" to LiveFeature.OtherAi, // Meta AI
    )

    /** Paquets exacts connus d'une fonction (pour ouvrir ses réglages de notifications). */
    fun packagesOf(feature: LiveFeature): List<String> = AI.filterValues { it == feature }.keys.toList()

    /** Drives et applis de courses : reconnus à un morceau de leur nom de paquet. */
    private val GROCERY = listOf(
        "leclerc", "carrefour", "auchan", "intermarche", "mousquetaires", "systemeu", "coursesu",
        "monoprix", "franprix", "chronodrive", "lidl", "casino", "houra", "picard", "grandfrais",
        "cora", "netto", "aldi", "biocoop", "naturalia", "greenweez", "lagranderecre",
    )
    /** Restauration à emporter (click & collect). */
    private val FOOD = listOf(
        "burgerking", "bkfr", "mcdonalds", "mcdo", "kfc", "subway", "dominos", "pizzahut", "quickrestaurants",
        "starbucks", "fiveguys", "otacos", "tacobell", "pokawa", "paul", "columbus", "toogoodtogo",
    )

    /** Paiements et épargne : montant reçu / envoyé / acheté. */
    private val PAYMENT = listOf(
        "paypal", "bitstack", "blip", "lydia", "sumeria", "revolut", "lunchr", "n26", "transferwise",
        "boursorama", "fortuneo", "hellobank", "coinbase", "binance", "kraken", "trading212", "wero", "paylib",
        "swile", "stackinsat", "deblock", "meria", "trade_republic", "traderepublic",
    )

    /** Sauvegarde et synchronisation des photos. */
    private val BACKUP = listOf("immich", "nextcloud", "photoprism", "syncthing", "seafile")
    private val PHOTO_APPS = setOf("com.google.android.apps.photos", "io.ente.photos")
    private val AMOUNT = Regex("""[-+]?\d+(?:[ .,]\d+)*\s?(?:€|eur\b|\$|usd\b|btc\b|sats?\b)|[€$]\s?\d+(?:[.,]\d+)?""", RegexOption.IGNORE_CASE)
    private const val PAYMENT_MS = 10 * 60_000L

    /** Navigation / aide à la conduite reconnue à son nom (Roole, Coyote…). */
    private val NAV_HINT = listOf("roole", "coyote", "waze", "maps", "citymapper", "mappy", "tomtom", "magicearth", "navigation", "gps")

    private val ORDER_WORDS = Regex(
        "commande|retrait|cr[ée]neau|drive|pr[êe]te?|pr[ée]paration|livraison|livreur|colis|order|pick ?up",
        RegexOption.IGNORE_CASE,
    )
    private val SLOT = Regex("""\b\d{1,2}\s?h\s?\d{2}\b|\b\d{1,2}\s?h\b|\b\d{1,2}:\d{2}\b""", RegexOption.IGNORE_CASE)

    /** Durée d'affichage d'une activité passagère (réponse d'IA prête, commande prête). */
    private const val AI_READY_MS = 5 * 60_000L
    private const val GROCERY_MS = 2 * 60 * 60_000L

    private val handler = Handler(Looper.getMainLooper())

    private val ANSWER = Regex("r[ée]pondre|d[ée]crocher|accepter|answer|accept", RegexOption.IGNORE_CASE)
    private val DECLINE = Regex("refuser|raccrocher|terminer|ignorer|decline|reject|hang ?up|\\bend\\b", RegexOption.IGNORE_CASE)
    private val DISTANCE = Regex("""\d+(?:[.,]\d+)?\s?(?:km|m|mi|ft)\b""", RegexOption.IGNORE_CASE)
    private val MINUTES = Regex("""\d+\s?(?:min|mn)\b|\d{1,2}[:h]\d{2}""", RegexOption.IGNORE_CASE)
    private val CLOCK_TIME = Regex("""\d{1,2}:\d{2}(?::\d{2})?""")
    private val MUTE = Regex("muet|couper le micro|micro|mute", RegexOption.IGNORE_CASE)
    private val SPEAKER = Regex("haut-parleur|haut parleur|speaker", RegexOption.IGNORE_CASE)
    private val CALL_WORDS = Regex("appel|\\bcall|visio", RegexOption.IGNORE_CASE)
    private const val ENDED_IGNORE_MS = 5000L

    /** Applis d'appels par Internet. */
    private val VOIP = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.plus",
        "org.thoughtcrime.securesms", "com.facebook.orca", "com.discord", "com.microsoft.teams",
        "com.google.android.apps.tachyon", "com.skype.raider", "com.viber.voip", "us.zoom.videomeetings",
        "com.instagram.android", "com.snapchat.android", "com.google.android.apps.meetings",
    )

    private fun inCommunication(ctx: Context) =
        runCatching { ctx.getSystemService(android.media.AudioManager::class.java).mode }.getOrNull() ==
            android.media.AudioManager.MODE_IN_COMMUNICATION

    private val TIMER_WORDS = Regex("minuteur|timer|restant|remaining", RegexOption.IGNORE_CASE)

    /** Fin du dernier repos pour lequel l'île s'est ouverte (par notification). */
    private val restPopped = HashMap<String, Long>()

    /** Début d'un appel en cours quand l'appli ne donne pas de chrono. */
    private val firstSeen = HashMap<String, Long>()

    /** Appels qu'on vient de voir se terminer (le son est revenu à la normale) : clé -> heure. */
    private val endedAt = HashMap<String, Long>()

    /**
     * Le téléphone a raccroché (le son repasse en mode normal) : on retire l'appel tout de suite,
     * sans attendre que l'appli Téléphone retire sa notification.
     */
    fun onCallEnded() {
        val keys = LiveRepository.removeIf { it.kind == LiveKind.Call && !IslandDemo.isDemo(it.key) }
        val now = System.currentTimeMillis()
        synchronized(endedAt) {
            endedAt.values.removeAll { now - it > ENDED_IGNORE_MS }
            keys.forEach { endedAt[it] = now }
        }
        synchronized(firstSeen) { keys.forEach { firstSeen.remove(it) } }
    }

    private fun justEnded(key: String) = synchronized(endedAt) {
        endedAt[key]?.let { System.currentTimeMillis() - it < ENDED_IGNORE_MS } == true
    }

    fun onPosted(ctx: Context, sbn: StatusBarNotification) {
        val a = runCatching { read(ctx, sbn) }.getOrNull()
        // Dernière mise à jour d'un appel déjà raccroché : on ne le fait pas revenir.
        if (a != null && a.kind == LiveKind.Call && justEnded(a.key)) return
        if (a != null) {
            LiveRepository.put(a)
            a.until?.let { t -> handler.postDelayed({ LiveRepository.expire() }, (t - System.currentTimeMillis()).coerceAtLeast(0) + 500) }
        } else onRemoved(sbn.key)
    }

    /**
     * Les applis que l'île affiche déjà comme activité (IA, drives) : l'aperçu des messages
     * les laisse de côté pour ne pas les montrer deux fois.
     */
    fun ownsPackage(ctx: Context, pkg: String): Boolean =
        AI[pkg]?.isOn(ctx) == true || (isGrocery(pkg) && LiveFeature.Groceries.isOn(ctx)) ||
            (pkg.matches(FOOD) && LiveFeature.FoodOrders.isOn(ctx)) || (pkg.matches(PAYMENT) && LiveFeature.Payments.isOn(ctx))

    fun onRemoved(key: String) {
        synchronized(firstSeen) { firstSeen.remove(key) }
        LiveRepository.remove(key)
    }

    private fun read(ctx: Context, sbn: StatusBarNotification): LiveActivity? {
        val a = readRaw(ctx, sbn) ?: return null
        return if (a.image != null && !featureOf(a).showImage(ctx)) a.copy(image = null) else a
    }

    /** Réglage (écran d'options) qui s'applique à cette activité. */
    fun featureOf(a: LiveActivity): LiveFeature = when (a.kind) {
        LiveKind.Assistant -> AI[a.packageName] ?: LiveFeature.OtherAi
        LiveKind.Grocery -> if (a.packageName.matches(FOOD)) LiveFeature.FoodOrders else LiveFeature.Groceries
        else -> LiveFeature.of(a.kind)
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

        // WhatsApp, Telegram, Signal… : certaines versions n'indiquent pas « appel » dans leur notification.
        // On la reconnaît si le son est en mode « communication » (appel internet) ou si le texte parle d'appel.
        val voip = ongoing && pkg in VOIP && (inCommunication(ctx) || CALL_WORDS.containsMatchIn("$title $text"))
        val isCall = n.category == Notification.CATEGORY_CALL || template.endsWith("\$CallStyle") || voip
        return when {
            isCall && (ongoing || n.fullScreenIntent != null) ->
                if (LiveFeature.Calls.isOn(ctx)) call(ctx, sbn, base, chrono) else null

            n.category == Notification.CATEGORY_ALARM && (ongoing || n.fullScreenIntent != null) ->
                if (LiveFeature.Alarms.isOn(ctx)) {
                    base.copy(kind = LiveKind.Alarm, ringing = true, actions = actions(n), short = CLOCK_TIME.find("$title $text")?.value.orEmpty())
                } else null

            ongoing && isClock(pkg, n) ->
                if (LiveFeature.Timers.isOn(ctx)) {
                    // Horloge Google / Nothing : le chrono est souvent dans une vue dessinée par l'appli.
                    val (viewClock, viewTexts) = if (chrono) null to emptyList()
                        else runCatching { WorkoutParser.viewClock(ctx, n) }.getOrDefault(null to emptyList())
                    val down = if (chrono) countDown else viewClock?.second ?: false
                    val timer = down || countDown || TIMER_WORDS.containsMatchIn("$title $text ${viewTexts.joinToString(" ")}")
                    base.copy(
                        kind = if (timer) LiveKind.Timer else LiveKind.Stopwatch,
                        title = title.ifEmpty { viewTexts.firstOrNull { WorkoutParser.findTime(it) == null }.orEmpty() },
                        chronoBase = if (chrono) n.`when` else viewClock?.first,
                        countDown = down,
                        short = CLOCK_TIME.find("$title $text")?.value
                            ?: viewTexts.firstNotNullOfOrNull { WorkoutParser.findTime(it) }.orEmpty(),
                        actions = actions(n),
                    )
                } else null

            ongoing && isWorkout(pkg, n) ->
                if (LiveFeature.Workout.isOn(ctx)) workout(ctx, sbn, base, chrono, countDown, max, progress) else null

            pkg in AI -> assistant(ctx, base, n, AI.getValue(pkg), ongoing, chrono, hasProgress, progress, max)

            isGrocery(pkg) -> order(ctx, base, n, LiveFeature.Groceries, ongoing, progress, max)

            pkg.matches(FOOD) -> order(ctx, base, n, LiveFeature.FoodOrders, ongoing, progress, max)

            pkg.matches(PAYMENT) ->
                if (LiveFeature.Payments.isOn(ctx) && !ongoing) {
                    val amount = (AMOUNT.find(title) ?: AMOUNT.find(text))?.value?.trim()
                    if (amount == null) null else base.copy(
                        kind = LiveKind.Payment,
                        short = amount,
                        image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
                        actions = actions(n),
                        until = System.currentTimeMillis() + PAYMENT_MS,
                        pop = true,
                    )
                } else null

            ongoing && (pkg.matches(BACKUP) || pkg in PHOTO_APPS) ->
                if (LiveFeature.Immich.isOn(ctx)) {
                    base.copy(
                        kind = LiveKind.Backup,
                        title = title.ifEmpty { "Sauvegarde des photos" },
                        progress = if (max > 0) progress else if (indeterminate) -1f else null,
                        actions = actions(n).take(1),
                    )
                } else null

            ongoing && (n.category == Notification.CATEGORY_NAVIGATION || pkg in NAVIGATION || pkg.matches(NAV_HINT)) ->
                if (LiveFeature.Navigation.isOn(ctx)) {
                    // Maps et Waze mettent l'heure d'arrivée et le temps restant dans le sous-texte.
                    val sub = ex.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString()?.trim().orEmpty()
                    val main = ex.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
                    base.copy(
                        kind = LiveKind.Navigation,
                        text = listOf(main, sub).filter { it.isNotEmpty() }.distinct().joinToString(" · "),
                        short = (DISTANCE.find(title) ?: DISTANCE.find(main))?.value.orEmpty(),
                        image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
                        actions = actions(n).take(1), // « Quitter » la navigation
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
            mute = if (ringing) null else actionMatching(n, MUTE),
            speaker = if (ringing) null else actionMatching(n, SPEAKER),
        )
    }

    /** Claude, ChatGPT, Gemini : réponse en cours (notification permanente) ou réponse prête. */
    private fun assistant(
        ctx: Context, base: LiveActivity, n: Notification, feature: LiveFeature,
        ongoing: Boolean, chrono: Boolean, hasProgress: Boolean, progress: Float, max: Int,
    ): LiveActivity? {
        if (!feature.isOn(ctx)) return null
        if (!ongoing && base.title.isEmpty() && base.text.isEmpty()) return null
        return base.copy(
            kind = LiveKind.Assistant,
            title = base.title.ifEmpty { feature.label },
            text = base.text.ifEmpty { if (ongoing) "En cours…" else "Réponse prête" },
            chronoBase = if (ongoing && chrono) n.`when` else null,
            progress = if (ongoing && hasProgress) (if (max > 0) progress else -1f) else null,
            short = if (ongoing) "" else "Prêt",
            image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
            actions = actions(n),
            until = if (ongoing) null else System.currentTimeMillis() + AI_READY_MS,
            pop = !ongoing,
        )
    }

    /** Séance de sport : on lit tout ce que l'appli donne (textes, vue personnalisée, chronos, boutons). */
    private fun workout(
        ctx: Context, sbn: StatusBarNotification, base: LiveActivity,
        chrono: Boolean, countDown: Boolean, max: Int, progress: Float,
    ): LiveActivity {
        val n = sbn.notification
        val app = runCatching {
            ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault("")
        val w = runCatching { WorkoutParser.read(ctx, n, app) }.getOrNull()
        val rest = w?.restEnd != null || countDown || REST_WORDS.containsMatchIn("${base.title} ${base.text}")
        val detail = listOfNotNull(
            w?.let { ww -> ww.setNo?.let { "Série " + (ww.setShort.takeIf { s -> '/' in s }?.replace("/", " / ") ?: "$it") } },
            w?.repsWeight?.takeIf { it.isNotEmpty() },
        ).joinToString(" · ")
        val a = base.copy(
            kind = LiveKind.Workout,
            title = w?.exercise?.takeIf { it.isNotEmpty() } ?: base.title.ifEmpty { if (rest) "Repos" else "Séance en cours" },
            text = detail.ifEmpty { base.text },
            chronoBase = w?.restEnd ?: w?.workoutStart ?: if (chrono) n.`when` else null,
            countDown = w?.restEnd != null || (w?.workoutStart == null && countDown),
            short = if (chrono || w?.restEnd != null || w?.workoutStart != null) "" else CLOCK_TIME.find("${base.title} ${base.text}")?.value.orEmpty(),
            progress = w?.progress ?: if (max > 0) progress else null,
            image = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.small() }.getOrNull(),
            actions = actions(n).filter { it.label != w?.complete?.label },
            workout = w,
        )
        // Fin du repos : l'île s'ouvre quelques secondes pour valider la série.
        val end = w?.restEnd
        if (w != null && end != null) {
            if (WorkoutPrefs.openAtRestEnd(ctx)) handler.postDelayed({
                val cur = LiveRepository.get(a.key) ?: return@postDelayed
                val now = System.currentTimeMillis()
                // Un nouveau repos a déjà commencé, ou on a déjà ouvert l'île pour ce repos : rien à faire.
                if ((cur.workout?.restEnd ?: 0L) > now) return@postDelayed
                synchronized(restPopped) {
                    if (restPopped[a.key]?.let { kotlin.math.abs(it - end) < 3000 } == true) return@postDelayed
                    restPopped[a.key] = end
                }
                val next = (cur.workout?.repsWeight?.takeIf { it.isNotEmpty() } ?: w.repsWeight)
                LiveRepository.put(cur.copy(pop = true, text = "Repos terminé" + (next.takeIf { it.isNotEmpty() }?.let { " · $it" } ?: "")))
            }, (end - System.currentTimeMillis()).coerceAtLeast(0) + 300)
        }
        return a
    }

    private fun isWorkout(pkg: String, n: Notification) =
        pkg in WORKOUT || n.category == "workout" || (WORKOUT_HINT.containsMatchIn(pkg) && !isClock(pkg, n))

    /** Drive de courses ou commande à emporter : statut et créneau, gardé 2 h si la notification n'est pas permanente. */
    private fun order(
        ctx: Context, base: LiveActivity, n: Notification, feature: LiveFeature,
        ongoing: Boolean, progress: Float, max: Int,
    ): LiveActivity? {
        if (!feature.isOn(ctx) || !(ongoing || ORDER_WORDS.containsMatchIn("${base.title} ${base.text}"))) return null
        val big = n.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val body = big.ifEmpty { base.text }
        return base.copy(
            kind = LiveKind.Grocery,
            text = body,
            short = (SLOT.find(base.title) ?: SLOT.find(body))?.value?.replace(" ", "").orEmpty(),
            progress = if (max > 0) progress else null,
            actions = actions(n),
            until = if (ongoing) null else System.currentTimeMillis() + GROCERY_MS,
            pop = !ongoing,
        )
    }

    private fun String.matches(names: List<String>) = split('.').any { seg -> names.any { seg.contains(it, ignoreCase = true) } }

    private fun isGrocery(pkg: String) = pkg.matches(GROCERY)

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
