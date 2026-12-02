package com.maitre.island.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import com.maitre.island.demo.IslandDemo
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.live.LiveFeature
import com.maitre.island.live.WorkoutPrefs
import androidx.compose.runtime.collectAsState
import com.maitre.island.messages.MESSAGE_DURATIONS
import com.maitre.island.messages.MessageContent
import com.maitre.island.messages.MessageOptions
import com.maitre.island.messages.MessageSource

private val OptMuted = Color(0xFF9A9A9A)

/** Écran ouvert par-dessus l'écran de configuration. */
sealed interface OptionsTarget {
    data class Message(val source: MessageSource, val icon: ImageBitmap?) : OptionsTarget
    data class Live(val feature: LiveFeature) : OptionsTarget
    data object Music : OptionsTarget
}

@Composable
fun OptionsScreen(target: OptionsTarget, onBack: () -> Unit) {
    val ctx = LocalContext.current
    // Quitter l'écran d'options retire l'exemple de l'île.
    DisposableEffect(target) { onDispose { IslandDemo.clear() } }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", tint = Color.White)
            }
            Spacer(Modifier.width(4.dp))
            if (target is OptionsTarget.Message && target.icon != null) {
                Image(target.icon, null, Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)))
                Spacer(Modifier.width(10.dp))
            }
            val title = when (target) {
                is OptionsTarget.Message -> target.source.label
                is OptionsTarget.Live -> target.feature.label
                OptionsTarget.Music -> "Musique"
            }
            Text(title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
        }
        if (target != OptionsTarget.Music) TestButton {
            when (target) {
                is OptionsTarget.Message -> IslandDemo.message(ctx, target.source)
                is OptionsTarget.Live -> IslandDemo.live(ctx, target.feature)
                OptionsTarget.Music -> Unit
            }
        }
        when (target) {
            is OptionsTarget.Message -> MessageOptionsContent(target)
            is OptionsTarget.Live -> LiveOptionsContent(target)
            OptionsTarget.Music -> MusicOptionsContent()
        }
    }
}

// ---------- Messageries ----------

@Composable
private fun MessageOptionsContent(target: OptionsTarget.Message) {
    val source = target.source
    val ctx = LocalContext.current
    var o by remember(source.id) { mutableStateOf(MessageOptions.load(ctx, source.id)) }
    fun update(n: MessageOptions) {
        o = n
        MessageOptions.save(ctx, source.id, n)
    }

    ActivityPreviewSection(target, version = o)
    SideIndicatorSection("msg_" + source.id)

    if (source.packages.isNotEmpty()) Section("Pop-up d'Android") { PopupButtons(source.packages) }

    Section("Ce que l'île affiche") {
        ChoiceRow(MessageContent.entries.map { it.label }, o.content.ordinal) {
            update(o.copy(content = MessageContent.entries[it]))
        }
        Text(
            when (o.content) {
                MessageContent.All -> "L'expéditeur et le début du message."
                MessageContent.SenderOnly -> "Le nom de l'expéditeur, sans le texte : pratique en public."
                MessageContent.AppOnly -> "Seulement « Nouveau message » avec l'icône de l'appli. Personne ne voit qui t'écrit."
            },
            color = OptMuted, fontSize = 13.sp,
        )
        ToggleRow("Photo du contact", null, o.showPhoto, enabled = o.content != MessageContent.AppOnly) {
            update(o.copy(showPhoto = it))
        }
        ToggleRow("Messages de groupe", null, o.showGroups, enabled = true) {
            update(o.copy(showGroups = it))
        }
        Hint("Désactivé : seuls les messages privés s'affichent (si l'appli précise qu'il s'agit d'un groupe).")
    }

    Section("Durée d'affichage") {
        ChoiceRow(MESSAGE_DURATIONS.map { "$it s" }, MESSAGE_DURATIONS.indexOf(o.seconds).coerceAtLeast(0)) {
            update(o.copy(seconds = MESSAGE_DURATIONS[it]))
        }
    }

    Section("Comportement") {
        ToggleRow("Petite vibration à l'arrivée", null, o.vibrate, enabled = true) {
            update(o.copy(vibrate = it))
        }
        Hint("En plus de la vibration normale du téléphone, quand l'île s'ouvre.")
        ToggleRow("Toucher l'aperçu ouvre la conversation", null, o.tapOpens, enabled = true) {
            update(o.copy(tapOpens = it))
        }
        Hint("Désactivé : toucher l'aperçu le referme simplement.")
    }

    TextButtonRow("Remettre les réglages par défaut") { update(MessageOptions()) }
}

// ---------- Activités en direct ----------

@Composable
private fun LiveOptionsContent(target: OptionsTarget.Live) {
    val feature = target.feature
    val ctx = LocalContext.current
    var tick by remember(feature) { mutableIntStateOf(0) }
    fun changed() { tick++ }
    // Relu à chaque changement : les valeurs viennent directement des préférences.
    val autoOpen = remember(tick) { feature.autoOpen(ctx) }
    val tapApp = remember(tick) { feature.tapOpensApp(ctx) }
    val alertMs = remember(tick) { feature.alertMs(ctx) }
    val showImage = remember(tick) { feature.showImage(ctx) }
    val below = remember(tick) { feature.chargeBelow(ctx) }

    Section("À propos") { Text(feature.description, color = OptMuted, fontSize = 14.sp) }

    ActivityPreviewSection(target, version = tick)
    SideIndicatorSection(feature.key)

    if (feature == LiveFeature.Workout) WorkoutOptions(tick) { changed() }

    val pkgs = remember(feature) { com.maitre.island.live.LiveReader.packagesOf(feature) }
    if (pkgs.isNotEmpty()) Section("Pop-up d'Android") { PopupButtons(pkgs) }

    if (feature.isAlert) {
        Section("Durée d'affichage") {
            val durations = LiveFeature.ALERT_DURATIONS
            ChoiceRow(durations.map { formatSeconds(it) }, durations.indexOf(alertMs).coerceAtLeast(0)) {
                feature.setAlertMs(ctx, durations[it]); changed()
            }
        }
        if (feature == LiveFeature.Charging) {
            Section("Quand l'afficher") {
                val levels = listOf(100, 80, 50, 20)
                ChoiceRow(levels.map { if (it == 100) "Toujours" else "Sous $it %" }, levels.indexOf(below).coerceAtLeast(0)) {
                    feature.setChargeBelow(ctx, levels[it]); changed()
                }
                Hint("Par exemple « Sous 20 % » : l'animation n'apparaît que si la batterie était presque vide.")
            }
        }
    } else {
        Section("Comportement") {
            if (feature.canRing || feature.canPop) {
                ToggleRow(
                    when (feature) {
                        LiveFeature.Calls -> "Ouvrir l'île quand ça sonne"
                        LiveFeature.Alarms -> "Ouvrir l'île quand l'alarme sonne"
                        else -> "Ouvrir l'île quand c'est prêt"
                    },
                    null, autoOpen, enabled = true,
                ) { feature.setAutoOpen(ctx, it); changed() }
                Hint("Désactivé : l'activité reste dans la petite pilule, touche-la pour voir le détail.")
            }
            ToggleRow("Toucher la pilule ouvre l'appli", null, tapApp, enabled = true) {
                feature.setTapOpensApp(ctx, it); changed()
            }
            Hint(
                "Activé : un appui ouvre directement " + when (feature) {
                    LiveFeature.Calls -> "l'appli Téléphone"
                    LiveFeature.Navigation -> "Maps ou Waze"
                    LiveFeature.Rides -> "Uber, Deliveroo…"
                    LiveFeature.Timers, LiveFeature.Alarms -> "l'Horloge"
                    LiveFeature.Claude, LiveFeature.ChatGpt, LiveFeature.Gemini, LiveFeature.OtherAi -> "l'appli d'IA"
                    LiveFeature.Workout -> "l'appli de sport"
                    else -> "l'appli concernée"
                } + ", au lieu du panneau de l'île."
            )
            if (feature == LiveFeature.Calls || feature == LiveFeature.Navigation || feature == LiveFeature.Rides) {
                ToggleRow(
                    when (feature) {
                        LiveFeature.Calls -> "Photo du contact"
                        LiveFeature.Navigation -> "Flèche de direction"
                        else -> "Image (chauffeur, restaurant…)"
                    },
                    null, showImage, enabled = true,
                ) { feature.setShowImage(ctx, it); changed() }
            }
        }
    }

    TextButtonRow("Remettre les réglages par défaut") {
        feature.setAutoOpen(ctx, true)
        feature.setTapOpensApp(ctx, false)
        feature.setAlertMs(ctx, 3500)
        feature.setShowImage(ctx, true)
        feature.setChargeBelow(ctx, 100)
        if (feature == LiveFeature.Workout) {
            WorkoutPrefs.setLeft(ctx, WorkoutPrefs.LEFT_SET)
            WorkoutPrefs.setNextAfterRest(ctx, true)
            WorkoutPrefs.setOpenAtRestEnd(ctx, true)
        }
        changed()
    }
}

// ---------- Sport et musculation ----------

/** Hevy, Strong, JEFIT… : ce que montre la pilule, et ce que l'île a lu dans la notification. */
@Composable
private fun WorkoutOptions(tick: Int, changed: () -> Unit) {
    val ctx = LocalContext.current
    val left = remember(tick) { WorkoutPrefs.left(ctx) }
    val next = remember(tick) { WorkoutPrefs.nextAfterRest(ctx) }
    val pop = remember(tick) { WorkoutPrefs.openAtRestEnd(ctx) }
    Section("Affichage de la séance") {
        Text("À gauche de la pilule", color = Color.White, fontSize = 14.sp)
        ChoiceRow(WorkoutPrefs.LEFT_CHOICES, left) { WorkoutPrefs.setLeft(ctx, it); changed() }
        Hint(
            when (left) {
                WorkoutPrefs.LEFT_SESSION -> "Exercice en cours sur le total (ex. 2/6), ou un petit anneau qui se remplit."
                WorkoutPrefs.LEFT_SET -> "Numéro de la série de l'exercice (ex. 3/4)."
                WorkoutPrefs.LEFT_DURATION -> "Depuis combien de temps dure la séance."
                else -> "Juste l'haltère."
            } + " Si l'appli ne donne pas l'info, l'haltère s'affiche à la place."
        )
        Text("À droite : le temps de repos qui reste.", color = Color.White, fontSize = 14.sp)
        ToggleRow("Repos fini : afficher reps × poids", null, next, enabled = true) {
            WorkoutPrefs.setNextAfterRest(ctx, it); changed()
        }
        Hint("Par exemple « 8 × 60 kg » pour la série suivante. Désactivé : la durée de la séance.")
        ToggleRow("Repos fini : ouvrir l'île pour valider", null, pop, enabled = true) {
            WorkoutPrefs.setOpenAtRestEnd(ctx, it); changed()
        }
        Hint("L'île s'ouvre quelques secondes avec le gros bouton « Valider la série ». Touche la pilule pour la rouvrir.")
    }
    Section("Ce que l'île lit") {
        val dump by com.maitre.island.live.WorkoutParser.lastDump.collectAsState()
        Text(
            dump.ifEmpty { "Rien pour l'instant. Lance une séance dans Hevy (ou Strong, JEFIT…), fais une série, puis reviens ici." },
            color = if (dump.isEmpty()) OptMuted else Color(0xFFDDDDDD), fontSize = 12.sp,
        )
        if (dump.isNotEmpty()) TextButtonRow("Copier (pour me l'envoyer)") {
            val cm = ctx.getSystemService(android.content.ClipboardManager::class.java)
            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Island", dump))
        }
        Hint("Le minuteur, la série et le bouton Valider dépendent de ce que l'appli met dans sa notification.")
    }
}

// ---------- Musique ----------

@Composable
private fun MusicOptionsContent() {
    Section("À propos") {
        Text(
            "Le morceau en cours (Spotify, YouTube Music, Deezer…) : pochette dans la pilule, contrôles quand tu touches l'île.",
            color = OptMuted, fontSize = 14.sp,
        )
    }
    ActivityPreviewSection(OptionsTarget.Music)
    SideIndicatorSection("music")
    Hint("La forme des boutons et de la barre de progression se règle dans l'onglet Île.")
}

private fun formatSeconds(ms: Int): String =
    if (ms % 1000 == 0) "${ms / 1000} s" else "%.1f s".format(ms / 1000f).replace('.', ',')

// ---------- Petits éléments communs ----------

/** Envoie un exemple dans l'île, avec les réglages ci-dessous, pour voir le rendu tout de suite. */
@Composable
private fun TestButton(onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().background(Color(0xFF161616), RoundedCornerShape(20.dp)).padding(16.dp)) {
        androidx.compose.material3.Button(
            onClick = onClick,
            modifier = Modifier.fillMaxWidth(),
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = Accent),
        ) {
            Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(6.dp))
            Text("Tester dans l'île")
        }
        Spacer(Modifier.height(6.dp))
        Hint("Un faux exemple s'affiche en haut de l'écran, avec les réglages choisis ci-dessous. Change un réglage puis reteste.")
    }
}

/** Choix unique parmi quelques options, en pastilles. */
@Composable
internal fun ChoiceRow(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { i, label ->
            val on = i == selected
            Text(
                label,
                color = if (on) Color.White else Color(0xFFCCCCCC),
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Accent else Color(0xFF262626))
                    .clickable { onSelect(i) }
                    .padding(horizontal = 6.dp, vertical = 10.dp),
            )
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = OptMuted, fontSize = 12.sp, modifier = Modifier.alpha(0.9f))
}

@Composable
private fun TextButtonRow(label: String, onClick: () -> Unit) {
    androidx.compose.material3.TextButton(onClick = onClick) { Text(label) }
}
