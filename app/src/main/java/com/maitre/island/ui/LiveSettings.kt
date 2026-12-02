package com.maitre.island.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.maitre.island.live.LiveFeature

private val SettingsMuted = Color(0xFF9A9A9A)

/** Section « Activités en direct » de l'écran de l'appli : un interrupteur par activité. */
@Composable
fun LiveSection(tick: Int, onOptions: (OptionsTarget) -> Unit) {
    val ctx = LocalContext.current
    var permTick by remember { mutableIntStateOf(0) }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { permTick++ }
    val btOk = remember(tick, permTick) {
        Build.VERSION.SDK_INT < 31 || granted(ctx, Manifest.permission.BLUETOOTH_CONNECT)
    }
    val callsOk = remember(tick, permTick) { granted(ctx, Manifest.permission.ANSWER_PHONE_CALLS) }

    Section("Activités") {
        Text(
            "En plus de la musique et des messages, l'île peut afficher ces activités. " +
                "Elles utilisent l'accès aux notifications (onglet Accueil). Touche ⚙ pour régler chacune.",
            color = SettingsMuted, fontSize = 14.sp,
        )
        MusicRow { onOptions(OptionsTarget.Music) }
        LiveFeature.entries.forEach { feature ->
            FeatureToggle(feature) { onOptions(OptionsTarget.Live(feature)) }
            when {
                feature == LiveFeature.Bluetooth && !btOk -> PermissionHint(
                    "Android demande l'autorisation « Appareils à proximité » pour lire le nom des écouteurs.",
                    "Autoriser",
                ) { askPermission.launch(Manifest.permission.BLUETOOTH_CONNECT) }

                feature == LiveFeature.Calls && !callsOk -> PermissionHint(
                    "Si Décrocher ou Raccrocher ne marche pas avec ton appli Téléphone, autorise la gestion des appels.",
                    "Autoriser",
                ) { askPermission.launch(Manifest.permission.ANSWER_PHONE_CALLS) }
            }
        }
    }
}

@Composable
private fun FeatureToggle(feature: LiveFeature, onOptions: () -> Unit) {
    val ctx = LocalContext.current
    var on by remember(feature) { mutableStateOf(feature.isOn(ctx)) }
    Column {
        // ⚙ visible même activité coupée : ses réglages restent à 3 appuis de l'accueil.
        ToggleRow(feature.label, null, on, enabled = true, onOptions = onOptions.takeIf { feature.hasOptions }) {
            on = it
            feature.set(ctx, it)
        }
        Text(feature.description, color = SettingsMuted, fontSize = 13.sp)
        Spacer(Modifier.height(4.dp))
    }
}

/** La musique est toujours affichée : juste une page ⚙ pour son fond et son aperçu. */
@Composable
private fun MusicRow(onOptions: () -> Unit) {
    Column {
        androidx.compose.foundation.layout.Row(
            Modifier.fillMaxWidth().clickable { onOptions() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Musique", color = Color.White, fontSize = 15.sp, modifier = Modifier.weight(1f))
            IconButton(onClick = onOptions) {
                Icon(Icons.Rounded.Settings, "Options de Musique", tint = SettingsMuted, modifier = Modifier.size(20.dp))
            }
        }
        Text("Le morceau en cours, toujours affiché. Touche ⚙ pour le fond et l'aperçu.", color = SettingsMuted, fontSize = 13.sp)
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PermissionHint(text: String, action: String, onClick: () -> Unit) {
    Column(Modifier.padding(start = 12.dp)) {
        Text(text, color = Color(0xFFFFB86B), fontSize = 13.sp)
        TextButton(onClick = onClick) { Text(action) }
    }
}

private fun granted(ctx: Context, permission: String) =
    ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED
