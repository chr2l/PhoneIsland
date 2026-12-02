package com.maitre.island.ui

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.SettingsBackup
import com.maitre.island.history.HistoryEntry
import com.maitre.island.history.NotificationHistory
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val HMuted = Color(0xFF9A9A9A)

/** Historique des notifications : recherche, appui = ouvrir l'appli. Tout reste sur le téléphone. */
@Composable
internal fun HistorySection() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { NotificationHistory.load(ctx) }
    var on by remember { mutableStateOf(NotificationHistory.isOn(ctx)) }
    val entries by NotificationHistory.entries.collectAsState()
    var query by remember { mutableStateOf("") }
    var shown by remember { mutableIntStateOf(30) }

    Section("Historique des notifications") {
        ToggleRow("Garder un historique", null, on, enabled = true) {
            on = it
            NotificationHistory.setOn(ctx, it)
        }
        Text(
            "Les 300 dernières notifications, gardées seulement sur ton téléphone. Pratique pour retrouver une notif effacée trop vite.",
            color = HMuted, fontSize = 13.sp,
        )
        if (!on) return@Section
        OutlinedTextField(
            value = query,
            onValueChange = { query = it; shown = 30 },
            placeholder = { Text("Rechercher (appli, nom, texte…)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
        )
        val filtered = remember(entries, query) {
            val q = query.trim()
            if (q.isEmpty()) entries
            else entries.filter { e -> listOf(e.app, e.title, e.text).any { it.contains(q, ignoreCase = true) } }
        }
        if (filtered.isEmpty()) {
            Text(if (entries.isEmpty()) "Rien pour l'instant." else "Aucun résultat.", color = HMuted, fontSize = 14.sp)
        }
        filtered.take(shown).forEach { e -> HistoryRow(e) }
        if (filtered.size > shown) {
            TextButton(onClick = { shown += 50 }) { Text("Voir plus (${filtered.size - shown})") }
        }
        if (entries.isNotEmpty()) {
            TextButton(onClick = { NotificationHistory.clear(ctx) }) { Text("Effacer l'historique") }
        }
    }
}

@Composable
private fun HistoryRow(e: HistoryEntry) {
    val ctx = LocalContext.current
    val time = remember(e.time) {
        val sameDay = System.currentTimeMillis() - e.time < 20 * 60 * 60_000L
        SimpleDateFormat(if (sameDay) "HH:mm" else "d MMM HH:mm", Locale.FRANCE).format(Date(e.time))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clickable {
                ctx.packageManager.getLaunchIntentForPackage(e.packageName)
                    ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    ?.let { runCatching { ctx.startActivity(it) } }
            }
            .padding(vertical = 6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(e.app, color = Accent, fontSize = 12.sp, maxLines = 1)
            Text(time, color = HMuted, fontSize = 12.sp)
        }
        if (e.title.isNotEmpty()) {
            Text(e.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (e.text.isNotEmpty()) {
            Text(e.text, color = Color(0xFFDDDDDD), fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Sauvegarder tous les réglages dans un fichier, et les remettre plus tard (après une réinstallation…). */
@Composable
internal fun BackupSection() {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) status = if (SettingsBackup.export(ctx, uri)) "Réglages sauvegardés." else "Échec de la sauvegarde."
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) status = if (SettingsBackup.import(ctx, uri)) "Réglages restaurés." else "Ce fichier n'est pas une sauvegarde d'Island."
    }
    Section("Sauvegarder les réglages") {
        Text(
            "Apparence, position, activités, messageries… tout est mis dans un fichier que tu gardes où tu veux.",
            color = HMuted, fontSize = 13.sp,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { save.launch("island-reglages.json") },
                colors = ButtonDefaults.buttonColors(containerColor = Accent),
            ) { Text("Sauvegarder") }
            OutlinedButton(onClick = { open.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                Text("Restaurer")
            }
        }
        status?.let { Text(it, color = Color.White, fontSize = 13.sp) }
    }
}
