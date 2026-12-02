package com.maitre.island.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp

/**
 * Android ne laisse pas une appli couper les pop-up d'une autre appli.
 * On ouvre donc directement la bonne page des Réglages d'Android : il reste un interrupteur à toucher.
 */
object PopupSettings {
    /** Page « Notifications » d'une appli (on y coupe « Pop-up » / « Afficher en haut de l'écran »). */
    fun openApp(ctx: Context, pkg: String) {
        val app = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, pkg)
        if (!start(ctx, app)) openAll(ctx)
    }

    /** Liste de toutes les applis dans « Notifications » d'Android. */
    fun openAll(ctx: Context) {
        if (start(ctx, Intent("android.settings.ALL_APPS_NOTIFICATION_SETTINGS"))) return
        if (start(ctx, Intent("android.settings.NOTIFICATION_SETTINGS"))) return
        start(ctx, Intent(Settings.ACTION_SETTINGS))
    }

    fun isInstalled(ctx: Context, pkg: String) =
        runCatching { ctx.packageManager.getApplicationInfo(pkg, 0) }.isSuccess

    private fun start(ctx: Context, i: Intent) =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

/** Bouton(s) « Couper les pop-up d'Android » pour ces applis (seulement celles installées). */
@Composable
internal fun PopupButtons(packages: List<String>) {
    val ctx = LocalContext.current
    val installed = packages.filter { PopupSettings.isInstalled(ctx, it) }
    if (installed.isEmpty()) {
        OutlinedButton(onClick = { PopupSettings.openAll(ctx) }, modifier = Modifier.fillMaxWidth()) {
            Text("Ouvrir les notifications d'Android")
        }
    } else {
        installed.forEach { pkg ->
            val name = runCatching {
                ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            OutlinedButton(onClick = { PopupSettings.openApp(ctx, pkg) }, modifier = Modifier.fillMaxWidth()) {
                Text(if (installed.size > 1) "Couper les pop-up de $name" else "Couper les pop-up d'Android")
            }
        }
    }
    Text(
        "Ouvre les réglages d'Android : désactive les pop-up (« Afficher en haut de l'écran » ou « Pop-up »). " +
            "La notification reste dans le volet et l'île continue de l'afficher.",
        color = Color(0xFF9A9A9A), fontSize = 12.sp,
    )
}
