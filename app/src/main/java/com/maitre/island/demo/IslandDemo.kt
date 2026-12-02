package com.maitre.island.demo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import androidx.core.graphics.drawable.toBitmap
import com.maitre.island.live.AlertKind
import com.maitre.island.live.IslandAlert
import com.maitre.island.live.LiveActivity
import com.maitre.island.live.LiveFeature
import com.maitre.island.live.LiveKind
import com.maitre.island.live.LiveRepository
import com.maitre.island.messages.IncomingMessage
import com.maitre.island.messages.MessageContent
import com.maitre.island.messages.MessageOptions
import com.maitre.island.messages.MessageRepository
import com.maitre.island.messages.MessageSource

/**
 * Bouton « Tester » : envoie dans l'île un faux message ou une fausse activité,
 * avec les options choisies, pour voir le rendu sans attendre un vrai événement.
 */
object IslandDemo {
    /** Préfixe des clés des fausses activités : un appui sur leurs boutons les ferme simplement. */
    const val PREFIX = "demo:"

    /** Durée de vie d'une fausse activité dans la pilule. */
    private const val LIVE_MS = 15_000L
    /** « Tester plusieurs activités » : un peu plus long, le temps de glisser de l'une à l'autre. */
    private const val SEVERAL_MS = 45_000L

    private val handler = Handler(Looper.getMainLooper())

    // ---------- Messages ----------

    /** Identifiant de la dernière fausse alerte (charge, écouteurs, sonnerie). */
    private var demoAlertId: Long? = null

    /** Retire tous les exemples en cours de l'île (nouveau test, ou écran d'options quitté). */
    fun clear() {
        handler.removeCallbacksAndMessages(null)
        LiveRepository.removeWhere { it.startsWith(PREFIX) }
        if (MessageRepository.current.value?.key?.startsWith(PREFIX) == true) MessageRepository.dismiss()
        demoAlertId?.let { LiveRepository.dismissAlert(it) }
        demoAlertId = null
    }

    /** Un nouveau test remplace le précédent : on retire l'ancien, puis on laisse l'île se replier. */
    private fun replace(show: () -> Unit) {
        clear()
        handler.postDelayed(show, 250)
    }

    fun message(ctx: Context, source: MessageSource) = replace { showMessage(ctx, source) }

    fun live(ctx: Context, feature: LiveFeature) = replace { showLive(ctx, feature) }

    private fun showMessage(ctx: Context, source: MessageSource) {
        MessageRepository.post(sampleMessage(ctx, source))
    }

    /** Faux message avec les options de la messagerie (aussi utilisé par l'aperçu de sa page). */
    fun sampleMessage(ctx: Context, source: MessageSource): IncomingMessage {
        val o = MessageOptions.load(ctx, source.id)
        val pkg = source.packages.firstOrNull { installed(ctx, it) } ?: source.packages.firstOrNull() ?: ctx.packageName
        val appName = source.label
        var sender = "Léa"
        var text = "Tu viens ce soir ? On se retrouve à 20 h devant le cinéma 🎬"
        when (o.content) {
            MessageContent.All -> Unit
            MessageContent.SenderOnly -> text = "Nouveau message"
            MessageContent.AppOnly -> {
                sender = appName
                text = "Nouveau message"
            }
        }
        val photo = o.showPhoto && o.content != MessageContent.AppOnly
        return IncomingMessage(
            id = 0,
            key = PREFIX + "msg_" + source.id,
            packageName = pkg,
            appName = appName,
            sender = sender,
            text = text,
            avatar = if (photo) initialBitmap("L", 0xFF5B7BD1.toInt()) else null,
            appIcon = appIcon(ctx, pkg),
            open = null,
            showMs = o.seconds * 1000L,
            vibrate = o.vibrate,
            tapOpens = o.tapOpens,
        )
    }

    // ---------- Activités ----------

    /**
     * Plusieurs fausses activités en même temps (minuteur, Maps, séance de sport) pour essayer
     * le glissement sur la pilule. Si de la musique joue, elle fait une page de plus.
     */
    fun several(ctx: Context) = replace {
        listOf(LiveFeature.Timers, LiveFeature.Navigation, LiveFeature.Workout).forEach { showLive(ctx, it, SEVERAL_MS) }
    }

    private fun showLive(ctx: Context, feature: LiveFeature, durationMs: Long = LIVE_MS) {
        sampleAlert(feature)?.let {
            LiveRepository.showAlert(it)
            demoAlertId = LiveRepository.alert.value?.id
            return
        }
        val a = sampleLive(ctx, feature, durationMs) ?: return
        LiveRepository.put(a)
        handler.postDelayed({ LiveRepository.expire() }, durationMs + 300)
    }

    /** Fausse animation passagère (charge, écouteurs, sonnerie), ou null pour une activité qui reste. */
    fun sampleAlert(feature: LiveFeature): IslandAlert? = when (feature) {
        LiveFeature.Charging -> alert(AlertKind.Charging, "Charge", "Plein dans 1 h 05", level = 42)
        LiveFeature.Bluetooth -> alert(AlertKind.Bluetooth, "Nothing Ear (a)", "Connecté", level = 80)
        LiveFeature.Ringer -> alert(AlertKind.Ringer, "Vibreur", ringer = AudioManager.RINGER_MODE_VIBRATE)
        LiveFeature.BatteryLow -> alert(AlertKind.BatteryLow, "Batterie faible", "Branche bientôt le téléphone", level = 18)
        LiveFeature.Network -> alert(AlertKind.Wifi, "Wi-Fi", "Connecté")
        LiveFeature.Flashlight -> alert(AlertKind.Flashlight, "Lampe torche", "Allumée")
        else -> null
    }

    /** Fausse activité en direct avec les options choisies (aussi utilisée par l'aperçu de sa page). */
    fun sampleLive(ctx: Context, feature: LiveFeature, durationMs: Long = LIVE_MS): LiveActivity? {
        val now = System.currentTimeMillis()
        val image = initialBitmap("L", 0xFF5B7BD1.toInt()).takeIf { feature.showImage(ctx) }
        val base = LiveActivity(
            key = PREFIX + feature.key,
            kind = LiveKind.Download,
            packageName = ctx.packageName,
            title = "",
            text = "",
            until = now + durationMs,
        )
        val a: LiveActivity = when (feature) {
            LiveFeature.Charging, LiveFeature.Bluetooth, LiveFeature.Ringer, LiveFeature.QuickReplies,
            LiveFeature.BatteryLow, LiveFeature.Network, LiveFeature.Flashlight -> return null
            LiveFeature.Calls -> base.copy(
                kind = LiveKind.Call, packageName = "com.google.android.dialer",
                title = "Léa", text = "Appel entrant", image = image, ringing = true,
            )
            LiveFeature.Alarms -> base.copy(
                kind = LiveKind.Alarm, packageName = "com.google.android.deskclock",
                title = "Alarme", text = "Réveil", short = "07:30", ringing = true,
            )
            LiveFeature.Timers -> base.copy(
                kind = LiveKind.Timer, packageName = "com.google.android.deskclock",
                title = "Minuteur", text = "Pâtes", chronoBase = now + 5 * 60_000L, countDown = true,
            )
            LiveFeature.Navigation -> base.copy(
                kind = LiveKind.Navigation, packageName = "com.google.android.apps.maps",
                title = "Dans 300 m", text = "Tourner à droite sur la rue de Rivoli", short = "300 m",
            )
            LiveFeature.Rides -> base.copy(
                kind = LiveKind.Ride, packageName = "com.ubercab",
                title = "Ton chauffeur arrive", text = "Peugeot 308 grise · AB-123-CD", short = "4 min",
                progress = 0.6f, image = image,
            )
            LiveFeature.Workout -> base.copy(
                kind = LiveKind.Workout, packageName = "com.hevy",
                title = "Développé couché", text = "Série 3 / 4 · 8 × 60 kg", chronoBase = now + 20_000L, countDown = true,
                progress = 0.35f,
                workout = com.maitre.island.live.WorkoutInfo(
                    exercise = "Développé couché", setNo = 3, setTotal = 4, exerciseNo = 2, exerciseTotal = 6,
                    reps = "8", weight = "60 kg", restEnd = now + 20_000L, workoutStart = now - 25 * 60_000L, progress = 0.35f,
                    minus = com.maitre.island.live.LiveAction("−15 s", null) {},
                    skip = com.maitre.island.live.LiveAction("Passer", null) {},
                    plus = com.maitre.island.live.LiveAction("+15 s", null) {},
                    complete = com.maitre.island.live.LiveAction("Valider", null) {},
                ),
            )
            LiveFeature.Claude -> assistant(base, "com.anthropic.claude")
            LiveFeature.ChatGpt -> assistant(base, "com.openai.chatgpt")
            LiveFeature.Gemini -> assistant(base, "com.google.android.apps.bard")
            LiveFeature.OtherAi -> assistant(base, "ai.perplexity.app.android")
            LiveFeature.Groceries -> base.copy(
                kind = LiveKind.Grocery, packageName = "com.leclerc.drive",
                title = "Commande prête", text = "Retrait au drive à partir de 18 h", pop = true,
            )
            LiveFeature.FoodOrders -> base.copy(
                kind = LiveKind.Grocery, packageName = "com.burgerking.fr",
                title = "Commande prête", text = "Commande n° 42 au comptoir", pop = true,
            )
            LiveFeature.Payments -> base.copy(
                kind = LiveKind.Payment, packageName = "com.paypal.android.p2pmobile",
                title = "+25,00 €", text = "Paiement reçu de Léa", short = "+25 €", pop = true,
            )
            LiveFeature.Immich -> base.copy(
                kind = LiveKind.Backup, packageName = "app.alextran.immich",
                title = "Sauvegarde des photos", text = "128 / 300", progress = 0.43f,
            )
            LiveFeature.Downloads -> base.copy(
                kind = LiveKind.Download, packageName = "com.android.chrome",
                title = "Téléchargement", text = "vacances.mp4", progress = 0.3f,
            )
        }
        return a
    }

    /** Ferme une fausse activité (appuyée sur Décrocher, Refuser…). */
    fun isDemo(key: String) = key.startsWith(PREFIX)

    private fun assistant(base: LiveActivity, pkg: String) = base.copy(
        kind = LiveKind.Assistant, packageName = pkg,
        title = "Réponse prête", text = "Voici trois idées de recettes rapides pour ce soir…", pop = true,
    )

    private fun alert(kind: AlertKind, title: String, text: String = "", level: Int? = null, ringer: Int = 2) =
        IslandAlert(0, kind, title, text, level = level, ringerMode = ringer)

    // ---------- Images ----------

    private fun installed(ctx: Context, pkg: String) =
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.isSuccess

    private fun appIcon(ctx: Context, pkg: String): Bitmap? =
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(128, 128, Bitmap.Config.ARGB_8888) }.getOrNull()

    /** Rond coloré avec une initiale, en guise de photo de contact. */
    private fun initialBitmap(letter: String, color: Int): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color }
        c.drawCircle(size / 2f, size / 2f, size / 2f, p)
        p.color = 0xFFFFFFFF.toInt()
        p.textSize = size * 0.5f
        p.textAlign = Paint.Align.CENTER
        p.isFakeBoldText = true
        c.drawText(letter, size / 2f, size / 2f - (p.descent() + p.ascent()) / 2, p)
        return bmp
    }
}
