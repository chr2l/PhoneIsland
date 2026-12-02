package com.maitre.island.ui

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.crash.CrashLog

private val CMuted = Color(0xFF9A9A9A)
private val CWarn = Color(0xFFFFB45C)

/** Bandeau sur l'accueil quand l'île a planté depuis la dernière visite. Touche = onglet Réglages. */
@Composable
internal fun CrashBanner(onOpen: () -> Unit) {
    val unseen by CrashLog.unseen.collectAsState()
    if (unseen == 0) return
    Row(
        Modifier
            .fillMaxWidth()
            .background(CWarn.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
            .clickable(onClick = onOpen)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.Warning, null, tint = CWarn, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (unseen == 1) "1 souci depuis ta dernière visite" else "$unseen soucis depuis ta dernière visite",
                color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            )
            Text("L'île a planté ou a été coupée. Touche pour voir et l'envoyer.", color = CMuted, fontSize = 13.sp)
        }
    }
}

/** Section « Plantages » de l'onglet Réglages : liste, partage, effacement. */
@Composable
internal fun CrashSection() {
    val ctx = LocalContext.current
    val incidents by CrashLog.incidents.collectAsState()
    var open by remember { mutableStateOf<Long?>(null) }
    var shown by remember { mutableIntStateOf(5) }
    var confirmTest by remember { mutableStateOf(false) }
    // Section affichée = incidents vus : le bandeau de l'accueil disparaît.
    LaunchedEffect(incidents) { CrashLog.markSeen() }

    Section("Plantages") {
        Text(
            "Island note tout seul quand l'île plante, se bloque ou est coupée par Android. " +
                "Rien n'est envoyé sans toi : touche « Envoyer » pour le partager (Claude, e-mail…).",
            color = CMuted, fontSize = 13.sp,
        )
        if (incidents.isEmpty()) {
            Text("✓ Aucun plantage noté.", color = Color(0xFF5BD178), fontSize = 14.sp)
        } else {
            incidents.take(shown).forEach { inc ->
                val expanded = open == inc.time
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { open = if (expanded) null else inc.time }
                        .padding(vertical = 4.dp),
                ) {
                    Text("${CrashLog.format(inc.time)} · ${inc.title}", color = Color.White, fontSize = 14.sp)
                    Text(
                        inc.details,
                        color = CMuted, fontSize = 11.sp,
                        maxLines = if (expanded) 40 else 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (incidents.size > shown) {
                TextButton(onClick = { shown += 10 }) { Text("Voir plus (${incidents.size - shown})") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "Rapport de plantage Island")
                            putExtra(Intent.EXTRA_TEXT, CrashLog.report(ctx))
                        }
                        ctx.startActivity(Intent.createChooser(send, "Envoyer le rapport"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Accent),
                ) { Text("Envoyer") }
                TextButton(onClick = { CrashLog.clear() }) { Text("Effacer") }
            }
        }
        TextButton(onClick = { confirmTest = true }) { Text("Tester (simuler un plantage)", fontSize = 13.sp) }
    }

    if (confirmTest) {
        AlertDialog(
            onDismissRequest = { confirmTest = false },
            title = { Text("Simuler un plantage ?") },
            text = { Text("L'appli va se fermer d'un coup. Rouvre-la : le plantage doit apparaître ici.") },
            confirmButton = {
                TextButton(onClick = { throw RuntimeException("Plantage de test demandé depuis Réglages") }) { Text("Planter") }
            },
            dismissButton = { TextButton(onClick = { confirmTest = false }) { Text("Annuler") } },
        )
    }
}
