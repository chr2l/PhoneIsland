package com.maitre.island.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.graphics.drawable.toBitmap
import com.maitre.island.messages.MessageSource
import com.maitre.island.messages.MessageSources
import com.maitre.island.Prefs
import com.maitre.island.clauwn.ClaudeAppShare
import com.maitre.island.overlay.IslandService
import kotlin.math.roundToInt

private val Card = Color(0xFF161616)
private val Muted = Color(0xFF9A9A9A)

/** Écran de configuration : permissions, clé API, réglage de la position. */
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
        resumeTick.intValue++
    }
}

@Composable
private fun SetupScreen(tick: Int) {
    val ctx = LocalContext.current
    val a11y = remember(tick) { isAccessibilityEnabled(ctx) }
    val notif = remember(tick) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    val claudeApp = remember(tick) { ClaudeAppShare.isInstalled(ctx) }
    val offset by Prefs.offsetDp.collectAsState()
    var key by remember { mutableStateOf(Prefs.apiKey(ctx)) }
    var model by remember { mutableStateOf(Prefs.model(ctx)) }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Text("Island", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text("Ta Dynamic Island pour Nothing Phone (3a) Pro", color = Muted)

        Step(
            done = a11y,
            title = "1. Service d'accessibilité",
            body = "Affiche l'île autour de la caméra et permet à ClauWn de capturer l'écran, uniquement quand tu appuies.",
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

        Section("3. ClauWn") {
            Text(
                if (claudeApp) "✓ Appli Claude trouvée : ClauWn lui envoie tes captures, avec ton compte habituel. Rien d'autre à faire."
                else "Installe l'appli Claude (Play Store) : ClauWn lui enverra tes captures. Sans elle, le menu de partage s'ouvrira.",
                color = if (claudeApp) Color(0xFF5BD178) else Muted, fontSize = 14.sp,
            )
            Text(
                "Optionnel : avec une clé API (console.anthropic.com), la réponse s'affiche directement dans l'île. " +
                    "Laisse vide pour utiliser l'appli Claude.",
                color = Muted, fontSize = 14.sp,
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it },
                label = { Text("Clé API (optionnelle)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = model,
                onValueChange = { model = it },
                label = { Text("Modèle") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(onClick = {
                Prefs.setApiKey(ctx, key)
                Prefs.setModel(ctx, model)
                Toast.makeText(ctx, "Enregistré", Toast.LENGTH_SHORT).show()
            }) { Text("Enregistrer") }
        }

        Section("4. Position de l'île") {
            Text("Fais glisser jusqu'à ce que la pilule entoure la caméra.", color = Muted, fontSize = 14.sp)
            Slider(
                value = offset.toFloat(),
                onValueChange = { Prefs.setOffset(ctx, it.roundToInt()) },
                valueRange = 0f..60f,
            )
            Text("$offset dp depuis le haut", color = Muted, fontSize = 13.sp)
        }

        MessagesSection(tick)

        Section("Utilisation") {
            Text(
                "• Un message arrive : l'île s'élargit 6 secondes. Touche-la pour ouvrir la conversation\n" +
                    "• Touche l'île : média (ou ClauWn si rien ne joue)\n" +
                    "• Appui long : ClauWn directement\n" +
                    "• Touche à côté : l'île se replie",
                color = Muted, fontSize = 14.sp,
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MessagesSection(tick: Int) {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(Prefs.messagesEnabled(ctx)) }
    var hideLocked by remember { mutableStateOf(Prefs.hideWhenLocked(ctx)) }
    // Les applis installées d'abord, puis les autres (grisées).
    val sources = remember(tick) {
        MessageSources.known
            .map { it to appIcon(ctx, it) }
            .sortedBy { (_, icon) -> icon == null }
    }

    Section("5. Aperçu des messages") {
        Text(
            "Quand un message arrive, l'île s'élargit et montre l'appli, l'expéditeur et le début du texte. " +
                "Choisis les applis concernées.",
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
            SourceToggle(source, icon, installed = icon != null, enabled = on)
        }
        SourceToggle(MessageSources.others, null, installed = true, enabled = on)
    }
}

@Composable
private fun SourceToggle(source: MessageSource, icon: ImageBitmap?, installed: Boolean, enabled: Boolean) {
    val ctx = LocalContext.current
    var checked by remember(source.id) { mutableStateOf(Prefs.sourceEnabled(ctx, source.id)) }
    val label = if (installed) source.label else "${source.label} (pas installée)"
    ToggleRow(label, icon, checked, enabled = enabled && installed) {
        checked = it
        Prefs.setSourceEnabled(ctx, source.id, it)
    }
}

@Composable
private fun ToggleRow(label: String, icon: ImageBitmap?, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(icon, null, Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)))
            Spacer(Modifier.width(10.dp))
        }
        Text(label, color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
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
private fun Section(title: String, content: @Composable () -> Unit) {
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
