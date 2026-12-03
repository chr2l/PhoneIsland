package com.maitre.island.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.maitre.island.demo.IslandDemo
import com.maitre.island.live.LiveFeature
import com.maitre.island.media.MediaListenerService
import com.maitre.island.overlay.IslandService

private val GuideMuted = Color(0xFF9A9A9A)
private val GuideOk = Color(0xFF5BD178)
private val GuideCard = Color(0xFF161616)

/** Premier lancement guidé : explique et demande chaque autorisation, une page à la fois. */
object Onboarding {
    private const val KEY_DONE = "onboarding_done"
    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun isDone(c: Context) = sp(c).getBoolean(KEY_DONE, false)
    fun markDone(c: Context) = sp(c).edit().putBoolean(KEY_DONE, true).apply()

    /** Au démarrage : guide montré seulement si jamais terminé et s'il manque l'essentiel. */
    fun shouldShow(c: Context, a11y: Boolean, notif: Boolean): Boolean {
        if (isDone(c)) return false
        if (a11y && notif) { markDone(c); return false }
        return true
    }

    fun notifAllowed(c: Context) =
        NotificationManagerCompat.getEnabledListenerPackages(c).contains(c.packageName)

    fun batteryFree(c: Context) =
        (c.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(c.packageName)

    fun granted(c: Context, perm: String) =
        ContextCompat.checkSelfPermission(c, perm) == PackageManager.PERMISSION_GRANTED

    /** Ouvre le premier écran qui existe sur ce téléphone (les marques changent parfois les réglages). */
    fun open(c: Context, vararg intents: Intent) {
        for (i in intents) {
            if (runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }

    fun appDetails(c: Context) =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))

    /** Page du service d'accessibilité d'Island directement (Android 13+), sinon la liste. */
    fun openAccessibility(c: Context) {
        val me = ComponentName(c, IslandService::class.java).flattenToString()
        val direct = if (Build.VERSION.SDK_INT >= 33)
            Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS").putExtra(Intent.EXTRA_COMPONENT_NAME, me)
        else null
        open(c, *listOfNotNull(direct, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)).toTypedArray())
    }

    /** Interrupteur d'Island dans « Accès aux notifications » directement, sinon la liste. */
    fun openNotifications(c: Context) {
        val me = ComponentName(c, MediaListenerService::class.java).flattenToString()
        open(
            c,
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
                .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, me),
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS),
        )
    }

    /** Fenêtre d'Android « Autoriser à toujours fonctionner en arrière-plan ? », sinon la liste. */
    fun openBattery(c: Context) = open(
        c,
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")),
        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
        appDetails(c),
    )
}

private const val PAGES = 6

/**
 * Le guide, en plein écran. [tick] change à chaque retour dans l'appli pour revérifier les autorisations.
 * [onFinish] est appelé quand on termine ou qu'on passe le guide.
 */
@Composable
fun OnboardingScreen(tick: Int, onFinish: () -> Unit) {
    val ctx = LocalContext.current
    var page by rememberSaveable { mutableIntStateOf(0) }
    var permTick by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }

    val a11y = remember(tick) { isAccessibilityEnabled(ctx) }
    val notif = remember(tick) { Onboarding.notifAllowed(ctx) }
    val battery = remember(tick) { Onboarding.batteryFree(ctx) }
    val bt = remember(tick, permTick) {
        Build.VERSION.SDK_INT < 31 || Onboarding.granted(ctx, Manifest.permission.BLUETOOTH_CONNECT)
    }
    val calls = remember(tick, permTick) { Onboarding.granted(ctx, Manifest.permission.ANSWER_PHONE_CALLS) }

    val finish = {
        Onboarding.markDone(ctx)
        onFinish()
    }
    BackHandler { if (page > 0) page-- else finish() }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp),
    ) {
        // En haut : où on en est, et « Passer » pour ceux qui connaissent déjà.
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Étape ${page + 1} sur $PAGES", color = GuideMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            if (page < PAGES - 1) TextButton(onClick = finish) { Text("Passer", color = GuideMuted) }
        }
        Dots(page)

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (page) {
                0 -> Welcome()
                1 -> PermissionPage(
                    emoji = "🏝️",
                    title = "Afficher l'île",
                    why = "Island utilise un service d'accessibilité pour dessiner l'île autour de la caméra, " +
                        "par-dessus toutes les applis. Pas besoin de l'autorisation « superposition » : celle-ci suffit.",
                    how = listOf(
                        "Touche « Ouvrir les réglages »",
                        "Choisis « Island » (parfois dans « Applis installées »)",
                        "Active l'interrupteur, puis « Autoriser »",
                        "Reviens ici avec le bouton retour",
                    ),
                    reassure = "Android affiche un message sérieux (« contrôle total de l'écran »). C'est normal : " +
                        "c'est le texte standard pour ce type de service. Island s'en sert seulement pour dessiner l'île " +
                        "et, si tu le veux, ranger la bannière de notification en double d'un petit geste vers le haut. " +
                        "Rien n'est lu, enregistré ou envoyé.",
                    done = a11y,
                    required = true,
                    action = "Ouvrir les réglages",
                    onAction = { Onboarding.openAccessibility(ctx) },
                    extra = { if (!a11y) RestrictedTip() },
                )
                2 -> PermissionPage(
                    emoji = "🔔",
                    title = "Lire les notifications",
                    why = "Pour montrer dans l'île la musique en cours, les messages (WhatsApp, SMS, Gmail…), " +
                        "les appels, minuteurs, trajets Maps ou Uber.",
                    how = listOf(
                        "Touche « Ouvrir les réglages »",
                        "Active « Island »",
                        "Confirme avec « Autoriser »",
                        "Reviens ici",
                    ),
                    reassure = "Tes notifications restent sur ton téléphone. Island n'a pas besoin d'Internet pour ça.",
                    done = notif,
                    required = true,
                    action = "Ouvrir les réglages",
                    onAction = { Onboarding.openNotifications(ctx) },
                    extra = { if (!notif) RestrictedTip() },
                )
                3 -> PermissionPage(
                    emoji = "🔋",
                    title = "Rester active",
                    why = "Pour économiser la batterie, Android coupe parfois les applis en arrière-plan. " +
                        "L'île disparaîtrait alors sans prévenir.",
                    how = listOf(
                        "Touche « Autoriser »",
                        "Réponds « Autoriser » dans la fenêtre d'Android",
                        "Si rien ne s'ouvre : Infos de l'appli → Batterie → « Aucune restriction »",
                    ),
                    reassure = "Island consomme très peu : l'île ne s'anime que quand il se passe quelque chose, " +
                        "et se met en pause écran éteint.",
                    done = battery,
                    required = false,
                    action = "Autoriser",
                    onAction = { Onboarding.openBattery(ctx) },
                    extra = {
                        if (!battery) TextButton(onClick = { Onboarding.open(ctx, Onboarding.appDetails(ctx)) }) {
                            Text("Infos de l'appli", color = Accent)
                        }
                    },
                )
                4 -> ExtrasPage(
                    bt = bt,
                    calls = calls,
                    askBt = { ask.launch(Manifest.permission.BLUETOOTH_CONNECT) },
                    askCalls = { ask.launch(Manifest.permission.ANSWER_PHONE_CALLS) },
                )
                else -> DonePage(a11y, notif)
            }
        }

        // En bas : Retour / Suivant (ou Terminer).
        Row(
            Modifier.fillMaxWidth().padding(bottom = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (page > 0) OutlinedButton(onClick = { page-- }, modifier = Modifier.weight(1f)) { Text("Retour") }
            val last = page == PAGES - 1
            val needed = (page == 1 && !a11y) || (page == 2 && !notif)
            Button(
                onClick = { if (last) finish() else page++ },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = if (needed) Color(0xFF2A2A2A) else Accent),
            ) {
                Text(
                    when {
                        last -> "Terminer"
                        page == 0 -> "C'est parti"
                        needed -> "Plus tard"
                        else -> "Suivant"
                    },
                )
            }
        }
    }
}

@Composable
private fun Dots(page: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(PAGES) { i ->
            Box(
                Modifier
                    .weight(1f)
                    .height(4.dp)
                    .background(if (i <= page) Accent else Color(0xFF2A2A2A), RoundedCornerShape(2.dp)),
            )
        }
    }
}

@Composable
private fun Welcome() {
    Spacer(Modifier.height(24.dp))
    // Petite île de démonstration.
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .width(150.dp)
                .height(38.dp)
                .background(Color(0xFF0A0A0A), RoundedCornerShape(19.dp))
                .padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterEnd,
        ) {
            Box(Modifier.size(10.dp).background(Accent, CircleShape))
        }
    }
    Spacer(Modifier.height(12.dp))
    Text("Bienvenue dans Island", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
    Text(
        "Une île animée autour de la caméra : la musique, les messages, les appels et tout ce qui est en cours, " +
            "d'un coup d'œil.",
        color = GuideMuted, fontSize = 16.sp,
    )
    GuideCardBox {
        Text("Ce qu'on va faire", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "Android demande ton accord pour certaines choses. On les voit une par une, " +
                "avec à chaque fois à quoi ça sert. Ça prend environ 1 minute.",
            color = GuideMuted, fontSize = 14.sp,
        )
    }
    GuideCardBox {
        Text("🔒  Tout reste sur ton téléphone", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "Island ne lit pas tes données pour les envoyer ailleurs. Pas de compte, pas de pub. " +
                "Internet sert seulement au bouton « Mettre à jour ».",
            color = GuideMuted, fontSize = 14.sp,
        )
    }
}

@Composable
private fun PermissionPage(
    emoji: String,
    title: String,
    why: String,
    how: List<String>,
    reassure: String,
    done: Boolean,
    required: Boolean,
    action: String,
    onAction: () -> Unit,
    extra: @Composable () -> Unit = {},
) {
    Text(emoji, fontSize = 44.sp)
    Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text(
        if (required) "Indispensable" else "Conseillé",
        color = if (required) Accent else GuideMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
    )
    Text(why, color = GuideMuted, fontSize = 16.sp)

    StatusLine(done)

    if (!done) {
        GuideCardBox {
            Text("Comment faire", color = Color.White, fontWeight = FontWeight.SemiBold)
            how.forEachIndexed { i, line -> Text("${i + 1}. $line", color = GuideMuted, fontSize = 14.sp) }
        }
        Button(
            onClick = onAction,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) { Text(action) }
    }
    extra()
    GuideCardBox {
        Text("Pourquoi c'est sans risque", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(reassure, color = GuideMuted, fontSize = 14.sp)
    }
}

@Composable
private fun StatusLine(done: Boolean, offText: String = "Pas encore activé") {
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (done) GuideOk.copy(alpha = 0.15f) else GuideCard, RoundedCornerShape(14.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            null,
            tint = if (done) GuideOk else GuideMuted,
            modifier = Modifier.size(22.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            if (done) "C'est activé, merci !" else offText,
            color = if (done) GuideOk else GuideMuted, fontSize = 15.sp,
        )
    }
}

@Composable
private fun RestrictedTip() {
    val ctx = LocalContext.current
    GuideCardBox {
        Text("L'interrupteur est grisé ?", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "Android bloque ce réglage pour les applis installées hors Play Store (« paramètre restreint »). " +
                "Pour le débloquer : ouvre les infos de l'appli, touche ⋮ en haut à droite, puis " +
                "« Autoriser les paramètres restreints ». Ensuite, reviens ici et recommence.",
            color = GuideMuted, fontSize = 14.sp,
        )
        TextButton(onClick = { Onboarding.open(ctx, Onboarding.appDetails(ctx)) }) {
            Text("Infos de l'appli", color = Accent)
        }
    }
}

@Composable
private fun ExtrasPage(bt: Boolean, calls: Boolean, askBt: () -> Unit, askCalls: () -> Unit) {
    Text("🎧", fontSize = 44.sp)
    Text("Petits plus", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
    Text("Facultatif", color = GuideMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Text(
        "Deux autorisations rapides, en un geste. Tu peux aussi les donner plus tard dans l'onglet Activités.",
        color = GuideMuted, fontSize = 16.sp,
    )
    ExtraRow(
        title = "Écouteurs Bluetooth",
        body = "Affiche le nom et la batterie de tes écouteurs quand ils se connectent. " +
            "Android appelle ça « Appareils à proximité ».",
        done = bt,
        onAsk = askBt,
    )
    ExtraRow(
        title = "Décrocher depuis l'île",
        body = "Pour que les boutons Décrocher et Raccrocher marchent avec toutes les applis Téléphone. " +
            "Android appelle ça « Téléphone ».",
        done = calls,
        onAsk = askCalls,
    )
}

@Composable
private fun ExtraRow(title: String, body: String, done: Boolean, onAsk: () -> Unit) {
    GuideCardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Color.White, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (done) GuideOk else GuideMuted,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(body, color = GuideMuted, fontSize = 14.sp)
        if (!done) OutlinedButton(onClick = onAsk) { Text("Autoriser") }
    }
}

@Composable
private fun DonePage(a11y: Boolean, notif: Boolean) {
    val ctx = LocalContext.current
    val ready = a11y && notif
    Text(if (ready) "🎉" else "⏳", fontSize = 44.sp)
    Text(
        if (ready) "L'île est prête !" else "Presque fini",
        color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold,
    )
    Text(
        if (ready) "Regarde en haut de l'écran, autour de la caméra."
        else "Il manque encore " + listOfNotNull(
            "« Afficher l'île »".takeIf { !a11y },
            "« Lire les notifications »".takeIf { !notif },
        ).joinToString(" et ") + ". Touche Retour pour y revenir, ou active-les plus tard depuis l'Accueil.",
        color = GuideMuted, fontSize = 16.sp,
    )
    if (a11y) {
        Button(
            onClick = { IslandDemo.live(ctx, LiveFeature.Charging) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) { Text("Essayer l'île") }
    }
    GuideCardBox {
        Text("Les gestes à connaître", color = Color.White, fontWeight = FontWeight.SemiBold)
        Text(
            "• Touche l'île : elle s'ouvre (musique, appel, minuteur…)\n" +
                "• Touche à côté : elle se replie\n" +
                "• Pour la déplacer : appli, onglet « L'île », curseurs\n" +
                "• Un message arrive : elle s'élargit quelques secondes",
            color = GuideMuted, fontSize = 14.sp,
        )
    }
    Text(
        "Tu pourras revoir ce guide à tout moment : onglet Réglages → « Revoir le guide ».",
        color = GuideMuted, fontSize = 13.sp,
    )
}

@Composable
private fun GuideCardBox(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(GuideCard, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}
