package com.maitre.island.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.IconButton
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import com.maitre.island.update.UpdateState
import com.maitre.island.update.Updater
import kotlinx.coroutines.launch
import com.maitre.island.messages.MessageSource
import com.maitre.island.messages.MessageSources
import com.maitre.island.Prefs
import com.maitre.island.ADJUST_MAX_DP
import com.maitre.island.PillAdjust
import com.maitre.island.overlay.CameraSpot
import com.maitre.island.overlay.IslandService
import kotlin.math.roundToInt

private val Card = Color(0xFF161616)
private val Muted = Color(0xFF9A9A9A)

/** Écran de configuration : permissions, position de la pilule, messages. */
class MainActivity : ComponentActivity() {
    // Incrémenté à chaque retour sur l'appli pour revérifier les permissions.
    private val resumeTick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.load(this)
        setContent { IslandTheme { SetupScreen(resumeTick.intValue) } }
    }

    override fun onResume() {
        super.onResume()
        Prefs.editing.value = true
        resumeTick.intValue++
    }

    override fun onPause() {
        super.onPause()
        Prefs.editing.value = false
    }
}

@Composable
private fun SetupScreen(tick: Int) {
    val ctx = LocalContext.current
    val a11y = remember(tick) { isAccessibilityEnabled(ctx) }
    val notif = remember(tick) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    // Écran de détail d'une appli ou d'une activité (null = écran principal).
    var target by remember { mutableStateOf<OptionsTarget?>(null) }
    BackHandler(enabled = target != null) { target = null }
    val mainScroll = rememberScrollState()
    val detailScroll = remember(target) { ScrollState(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .verticalScroll(if (target == null) mainScroll else detailScroll)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        val shown = target
        if (shown != null) {
            OptionsScreen(shown, onBack = { target = null })
        } else {
            Spacer(Modifier.height(24.dp))
            Text("Island", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
            Text("Ta Dynamic Island pour Nothing Phone (3a) Pro", color = Muted)

            Step(
                done = a11y,
                title = "1. Service d'accessibilité",
                body = "Affiche l'île autour de la caméra, par-dessus les autres applis.",
                action = "Activer",
            ) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

            Step(
                done = notif,
                title = "2. Accès aux notifications",
                body = "Permet de voir et contrôler la musique en cours, et d'afficher dans l'île les messages reçus (WhatsApp, SMS, Gmail…).",
                action = "Autoriser",
            ) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }

            Section("« Paramètre restreint » ?") {
                Text(
                    "Si l'appli est installée hors Play Store, Android bloque ces deux réglages. " +
                        "Ouvre les infos de l'appli, menu ⋮, puis « Autoriser les paramètres restreints ».",
                    color = Muted, fontSize = 14.sp,
                )
                TextButton(onClick = {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
                    )
                }) { Text("Infos de l'appli") }
            }

            UpdateSection(tick)

            PositionSection(tick)

            MessagesSection(tick) { target = it }

            LiveSection(tick) { target = OptionsTarget.Live(it) }

            Section("Utilisation") {
                Text(
                    "• Un message arrive : l'île s'élargit quelques secondes (réglable par appli). Touche-la pour ouvrir la conversation\n" +
                        "• Appel, minuteur, Maps, Uber… : visibles dans la pilule. Touche-la pour les détails\n" +
                        "• Touche l'île : contrôles de la musique en cours\n" +
                        "• Appui long puis glisser : déplacer l'île\n" +
                        "• Touche à côté : l'île se replie",
                    color = Muted, fontSize = 14.sp,
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun UpdateSection(tick: Int) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by Updater.state.collectAsState()
    val canInstall = remember(tick) { Updater.canInstall(ctx) }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "?" }

    Section("Mise à jour") {
        Text("Version installée : $version", color = Muted, fontSize = 14.sp)
        when (val s = state) {
            is UpdateState.Downloading -> Text("Téléchargement… ${s.percent} %", color = Color.White, fontSize = 14.sp)
            UpdateState.Installing -> Text("Confirme l'installation dans la fenêtre d'Android.", color = Color.White, fontSize = 14.sp)
            is UpdateState.Error -> Text("Échec : ${s.message}", color = Color(0xFFFF7A7A), fontSize = 14.sp)
            UpdateState.Idle -> Unit
        }
        if (!canInstall) {
            Text(
                "La première fois, autorise Island à installer des applis, puis reviens ici.",
                color = Muted, fontSize = 14.sp,
            )
            OutlinedButton(onClick = { Updater.openInstallPermission(ctx) }) { Text("Autoriser") }
        } else {
            val busy = state is UpdateState.Downloading
            Button(
                onClick = { scope.launch { Updater.update(ctx) } },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
            ) { Text("Mettre à jour") }
        }
    }
}

@Composable
private fun PositionSection(tick: Int) {
    val ctx = LocalContext.current
    val adjust by Prefs.adjust.collectAsState()
    val spot = remember(tick) { CameraSpot.find(ctx) }
    val phone = remember { CameraSpot.phoneName() }

    Section("3. Position de l'île") {
        Text(
            if (spot.detected) "✓ $phone : caméra trouvée, l'île se place toute seule dessus."
            else "$phone : ce téléphone n'indique pas où est sa caméra. L'île est centrée en haut ; ajuste-la ci-dessous.",
            color = if (spot.detected) Color(0xFF5BD178) else Muted, fontSize = 14.sp,
        )
        Text(
            "Écran ${spot.screenWidth} px · caméra x=${spot.centerX} y=${spot.centerY}" +
                (if (spot.raw.isNotEmpty()) " · encoche ${spot.raw}" else ""),
            color = Muted, fontSize = 11.sp,
        )
        Text(
            "Un peu décalée ? Maintiens ton doigt sur l'île puis fais-la glisser, ou utilise les curseurs.",
            color = Muted, fontSize = 14.sp,
        )
        AdjustSlider("Gauche / droite", adjust.xDp, -ADJUST_MAX_DP..ADJUST_MAX_DP, "dp") {
            Prefs.setAdjust(ctx, adjust.copy(xDp = it))
        }
        AdjustSlider("Haut / bas", adjust.yDp, -ADJUST_MAX_DP..ADJUST_MAX_DP, "dp") {
            Prefs.setAdjust(ctx, adjust.copy(yDp = it))
        }
        AdjustSlider("Taille de l'île", adjust.sizePct, 60..130, "%") {
            Prefs.setAdjust(ctx, adjust.copy(sizePct = it))
        }
        val hideFs by Prefs.hideInFullscreen.collectAsState()
        ToggleRow("Cacher l'île pendant une vidéo ou un média en plein écran", null, hideFs, enabled = true) {
            Prefs.setHideInFullscreen(ctx, it)
        }
        if (adjust != PillAdjust()) {
            TextButton(onClick = { Prefs.resetAdjust(ctx) }) { Text("Remettre la position automatique") }
        }
    }
}

@Composable
private fun AdjustSlider(label: String, value: Int, range: IntRange, unit: String, onChange: (Int) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth()) {
            Text(label, color = Color.White, fontSize = 14.sp, modifier = Modifier.weight(1f))
            val shown = if (unit == "dp" && value > 0) "+$value" else "$value"
            Text("$shown $unit", color = Muted, fontSize = 13.sp)
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun MessagesSection(tick: Int, onOptions: (OptionsTarget) -> Unit) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.messagesEnabled(ctx)) }
    var hideLocked by remember { mutableStateOf(Prefs.hideWhenLocked(ctx)) }
    // Les applis installées d'abord, puis les autres (grisées).
    val sources = remember(tick) {
        MessageSources.known
            .map { it to appIcon(ctx, it) }
            .sortedBy { (_, icon) -> icon == null }
    }

    Section("4. Aperçu des messages") {
        Text(
            "Quand un message arrive, l'île s'élargit et montre l'appli, l'expéditeur et le début du texte. " +
                "Choisis les applis concernées, et touche ⚙ pour régler chacune (durée, texte masqué, photo…).",
            color = Muted, fontSize = 14.sp,
        )
        ToggleRow("Activer l'aperçu", null, on, enabled = true) {
            on = it
            Prefs.setMessagesEnabled(ctx, it)
        }
        ToggleRow("Masquer le texte si le téléphone est verrouillé", null, hideLocked, enabled = on) {
            hideLocked = it
            Prefs.setHideWhenLocked(ctx, it)
        }
        Spacer(Modifier.height(4.dp))
        sources.forEach { (source, icon) ->
            SourceToggle(source, icon, installed = icon != null, enabled = on) { onOptions(OptionsTarget.Message(source, icon)) }
        }
        SourceToggle(MessageSources.others, null, installed = true, enabled = on) {
            onOptions(OptionsTarget.Message(MessageSources.others, null))
        }
    }
}

@Composable
private fun SourceToggle(source: MessageSource, icon: ImageBitmap?, installed: Boolean, enabled: Boolean, onOptions: () -> Unit) {
    val ctx = LocalContext.current
    var checked by remember(source.id) { mutableStateOf(Prefs.sourceEnabled(ctx, source.id)) }
    val label = if (installed) source.label else "${source.label} (pas installée)"
    ToggleRow(label, icon, checked, enabled = enabled && installed, onOptions = onOptions.takeIf { checked }) {
        checked = it
        Prefs.setSourceEnabled(ctx, source.id, it)
    }
}

@Composable
internal fun ToggleRow(
    label: String,
    icon: ImageBitmap?,
    checked: Boolean,
    enabled: Boolean,
    onOptions: (() -> Unit)? = null,
    onChange: (Boolean) -> Unit,
) {
    val canOpen = onOptions != null && enabled
    Row(
        Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .then(if (canOpen) Modifier.clickable { onOptions?.invoke() } else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
        if (canOpen) {
            IconButton(onClick = { onOptions?.invoke() }) {
                Icon(Icons.Rounded.Settings, "Options de $label", tint = Muted, modifier = Modifier.size(20.dp))
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = Accent),
        )
    }
}

/** Icône de la première version installée de l'appli, ou null si elle n'est pas sur le téléphone. */
private fun appIcon(ctx: Context, source: MessageSource): ImageBitmap? =
    source.packages.firstNotNullOfOrNull { pkg ->
        runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(96, 96).asImageBitmap() }.getOrNull()
    }

@Composable
private fun Step(done: Boolean, title: String, body: String, action: String, onClick: () -> Unit) {
    Section(title) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (done) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                null,
                tint = if (done) Color(0xFF5BD178) else Muted,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(8.dp))
            Text(if (done) "Activé" else "Pas encore activé", color = if (done) Color(0xFF5BD178) else Muted)
        }
        Text(body, color = Muted, fontSize = 14.sp)
        if (!done) OutlinedButton(onClick = onClick) { Text(action) }
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Card, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
        content()
    }
}

private fun isAccessibilityEnabled(ctx: Context): Boolean {
    val me = ComponentName(ctx, IslandService::class.java)
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    return enabled.split(':').any {
        it.equals(me.flattenToString(), ignoreCase = true) || it.equals(me.flattenToShortString(), ignoreCase = true)
    }
}
