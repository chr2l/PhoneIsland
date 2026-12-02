package com.maitre.island.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.maitre.island.Prefs

private val Grey = Color(0xFF9A9A9A)

/**
 * Section « Batterie » de l'onglet Réglages : ce que l'appli a consommé depuis son démarrage,
 * le mode économie, et un raccourci vers la page batterie d'Android pour Island.
 */
@Composable
internal fun BatterySection(tick: Int) {
    val ctx = LocalContext.current
    val eco by Prefs.eco.collectAsState()
    val usage = remember(tick) { CpuUsage.now() }

    Section("Batterie") {
        Text(usage.summary(), color = Color.White, fontSize = 14.sp)
        Text(usage.verdict(), color = usage.color(), fontSize = 14.sp)
        ToggleRow(
            label = "Économie de batterie",
            icon = null,
            checked = eco,
            enabled = true,
        ) { Prefs.setEco(ctx, it) }
        Text(
            "Allumé : les barres de musique, le point qui respire et la roue de chargement restent immobiles. " +
                "Le reste de l'île marche pareil.",
            color = Grey, fontSize = 13.sp,
        )
        Text(
            "Pour le chiffre exact sur la journée, Android le donne dans sa page batterie.",
            color = Grey, fontSize = 13.sp,
        )
        OutlinedButton(onClick = { openBatteryPage(ctx) }) { Text("Utilisation de la batterie d'Island") }
    }
}

/** Temps de processeur utilisé par Island depuis que l'appli tourne (île et réglages compris). */
private data class CpuUsage(val cpuMs: Long, val runMs: Long) {
    /** Secondes de processeur par heure : la mesure la plus parlante. */
    val perHour: Long get() = if (runMs < 60_000) 0 else cpuMs * 3_600_000 / runMs / 1000

    fun summary(): String {
        val h = runMs / 3_600_000
        val m = runMs / 60_000 % 60
        val since = if (h > 0) "$h h ${"%02d".format(m)}" else "$m min"
        val cpuS = cpuMs / 1000
        val cpu = if (cpuS >= 60) "${cpuS / 60} min ${cpuS % 60} s" else "$cpuS s"
        return "Depuis $since, Island a fait travailler le processeur $cpu (environ $perHour s par heure)."
    }

    fun verdict(): String = when {
        runMs < 10 * 60_000 -> "Mesure en cours : reviens dans quelques heures pour un chiffre fiable."
        perHour <= 20 -> "✓ Consommation très faible."
        perHour <= 60 -> "✓ Consommation faible."
        perHour <= 180 -> "Consommation moyenne : le mode économie peut aider."
        else -> "Consommation élevée : allume le mode économie, et dis-le-moi."
    }

    fun color(): Color = when {
        runMs < 10 * 60_000 -> Grey
        perHour <= 60 -> Color(0xFF5BD178)
        perHour <= 180 -> Color(0xFFFFB74D)
        else -> Color(0xFFFF7A7A)
    }

    companion object {
        fun now() = CpuUsage(
            cpuMs = Process.getElapsedCpuTime(),
            runMs = SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime(),
        )
    }
}

/** Page « Utilisation de la batterie » d'Android pour Island, sinon la fiche de l'appli. */
private fun openBatteryPage(ctx: Context) {
    val pkg = Uri.parse("package:${ctx.packageName}")
    val tries = listOf(
        Intent("android.settings.VIEW_ADVANCED_POWER_USAGE_DETAIL", pkg),
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, pkg),
    )
    for (i in tries) {
        if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
