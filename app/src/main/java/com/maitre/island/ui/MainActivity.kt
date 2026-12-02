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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Chat
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.vector.ImageVector
import com.maitre.island.live.LiveFeature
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
import kotlinx.coroutines.delay
import androidx.compose.animation.animateColorAsState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot

private val Card = Color(0xFF161616)
private val Muted = Color(0xFF9A9A9A)
private val Ok = Color(0xFF5BD178)

/** Les onglets du tableau de bord, dans l'ordre de la barre du bas. */
internal enum class Tab(val label: String, val icon: ImageVector) {
    Home("Accueil", Icons.Rounded.Home),
    Island("Île", Icons.Rounded.Tune),
    Messages("Messages", Icons.AutoMirrored.Rounded.Chat),
    Live("Activités", Icons.Rounded.Bolt),
    Settings("Réglages", Icons.Rounded.Settings),
}

/** Tableau de bord : un onglet par thème (état, position, messages, activités, réglages). */
class MainActivity : ComponentActivity() {
    // Incrémenté à chaque retour sur l'appli pour revérifier les permissions.
    private val resumeTick = mutableIntStateOf(0)
    private val resumed = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Prefs.load(this)
        setContent { IslandTheme { SetupScreen(resumeTick.intValue, resumed.value) } }
    }

    override fun onResume() {
        super.onResume()
        resumed.value = true
        resumeTick.intValue++
    }

    override fun onPause() {
        super.onPause()
        resumed.value = false
        Prefs.editing.value = false
    }
}

@Composable
private fun SetupScreen(tick: Int, resumed: Boolean) {
    val ctx = LocalContext.current
    val a11y = remember(tick) { isAccessibilityEnabled(ctx) }
    val notif = remember(tick) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    val tab = Tab.entries[tabIndex]
    // Écran de détail d'une appli ou d'une activité (null = onglets).
    var target by remember { mutableStateOf<OptionsTarget?>(null) }
    // Premier lancement : guide pas à pas (ou rouvert depuis Réglages).
    var guide by rememberSaveable { mutableStateOf(Onboarding.shouldShow(ctx, a11y, notif)) }
    if (guide) {
        OnboardingScreen(tick) { guide = false; tabIndex = Tab.Home.ordinal }
        return
    }
    // Carte vers laquelle défiler (recherche ou pastilles), puis à faire briller un instant.
    var pendingSection by remember { mutableStateOf<String?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    fun go(dest: SearchDest) {
        when (dest) {
            is SearchDest.InTab -> { target = null; tabIndex = dest.tab.ordinal; pendingSection = dest.section }
            is SearchDest.InPage -> { target = dest.target; pendingSection = dest.section }
        }
    }
    BackHandler(enabled = target != null) { target = null }
    BackHandler(enabled = target == null && tab != Tab.Home) { tabIndex = Tab.Home.ordinal }

    // Contour orange autour de l'île seulement pendant qu'on règle sa position.
    LaunchedEffect(resumed, tab, target) {
        Prefs.editing.value = resumed && tab == Tab.Island && target == null
    }

    val scrolls = remember { Tab.entries.map { ScrollState(0) } }
    val detailScroll = remember(target) { ScrollState(0) }
    val anchors = remember(tabIndex, target) { mutableMapOf<String, Float>() }
    var viewportTop by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(pendingSection, tabIndex, target) {
        val section = pendingSection ?: return@LaunchedEffect
        delay(120) // laisse le nouvel écran se mettre en place
        val scroll = if (target == null) scrolls[tabIndex] else detailScroll
        anchors[section]?.let { y -> scroll.animateScrollTo((scroll.value + y - viewportTop - 24f).roundToInt().coerceAtLeast(0)) }
        highlighted = section
        pendingSection = null
    }
    LaunchedEffect(highlighted) {
        if (highlighted == null) return@LaunchedEffect
        delay(1600)
        highlighted = null
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .safeDrawingPadding(),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .onGloballyPositioned { viewportTop = it.positionInRoot().y }
                .verticalScroll(if (target == null) scrolls[tabIndex] else detailScroll)
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CompositionLocalProvider(LocalSectionAnchors provides anchors, LocalHighlightedSection provides highlighted) {
            val shown = target
            if (shown != null) {
                OptionsScreen(shown, onBack = { target = null })
            } else {
                Spacer(Modifier.height(16.dp))
                when (tab) {
                    Tab.Home -> HomeTab(tick, a11y, notif, onGuide = { guide = true }, go = ::go)
                    Tab.Island -> {
                        TabTitle("L'île", "Position et apparence. Sur cet onglet, l'île a un contour pour bien la voir.")
                        JumpChips(
                            listOf(
                                "Position" to "Placement automatique",
                                "Plein écran" to "Plein écran",
                                "Gestes" to "Gestes",
                                "Plusieurs activités" to "Plusieurs activités en même temps",
                                "Taille" to "Taille",
                                "Couleurs" to "Couleurs et forme",
                                "Boutons" to "Boutons et barre de progression",
                            ),
                        ) { pendingSection = it }
                        PositionSection(tick)
                        AppearanceSection()
                    }
                    Tab.Messages -> {
                        TabTitle("Messages", "Montre dans l'île les messages qui arrivent.")
                        MessagesSection(tick) { target = it }
                    }
                    Tab.Live -> {
                        TabTitle("Activités en direct", "Appels, minuteurs, trajets, téléchargements… suivis dans l'île.")
                        LiveSection(tick) { target = it }
                    }
                    Tab.Settings -> {
                        TabTitle("Réglages", null)
                        SettingsTab(tick) { guide = true }
                    }
                }
            }
            }
            Spacer(Modifier.height(24.dp))
        }
        if (target == null) {
            NavigationBar(containerColor = Color(0xFF101010), windowInsets = WindowInsets(0)) {
                Tab.entries.forEach { t ->
                    NavigationBarItem(
                        selected = t == tab,
                        onClick = { tabIndex = t.ordinal },
                        icon = { Icon(t.icon, null) },
                        label = { Text(t.label, fontSize = 12.sp, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            indicatorColor = Accent.copy(alpha = 0.35f),
                            unselectedIconColor = Muted,
                            unselectedTextColor = Muted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun TabTitle(title: String, subtitle: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        if (subtitle != null) Text(subtitle, color = Muted, fontSize = 14.sp)
    }
}

@Composable
private fun HomeTab(tick: Int, a11y: Boolean, notif: Boolean, onGuide: () -> Unit, go: (SearchDest) -> Unit) {
    fun goTo(tab: Tab) = go(SearchDest.InTab(tab, null))
    val ctx = LocalContext.current
    val missing = listOf(a11y, notif).count { !it }

    Text("Island", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
    Text("Une île animée autour de la caméra, pour la musique, les messages et les activités en cours.", color = Muted)

    // Règle des 3 clics : n'importe quel réglage se trouve d'ici.
    SettingsSearchBox(go)

    // État général, en un coup d'œil.
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (missing == 0) Ok.copy(alpha = 0.15f) else Accent.copy(alpha = 0.18f), RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (missing == 0) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
            null,
            tint = if (missing == 0) Ok else Accent,
            modifier = Modifier.size(28.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                if (missing == 0) "L'île est prête" else if (missing == 1) "Encore 1 autorisation" else "Encore 2 autorisations",
                color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
            )
            Text(
                if (missing == 0) "Tout est activé. Règle le reste dans les onglets du bas."
                else "Active ce qui manque ci-dessous pour faire apparaître l'île.",
                color = Muted, fontSize = 14.sp,
            )
        }
    }

    CrashBanner { goTo(Tab.Settings) }

    Step(
        done = a11y,
        title = "Afficher l'île",
        body = "Le service d'accessibilité dessine l'île autour de la caméra, par-dessus les autres applis.",
        action = "Activer",
    ) { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }

    Step(
        done = notif,
        title = "Lire les notifications",
        body = "Pour montrer la musique, les messages (WhatsApp, SMS, Gmail…) et les activités en cours.",
        action = "Autoriser",
    ) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }

    if (missing > 0) RestrictedHelp()
    if (missing > 0) TextButton(onClick = onGuide) { Text("Besoin d'aide ? Suivre le guide pas à pas") }

    // Raccourcis vers les autres onglets, avec leur état.
    val messagesOn = remember(tick) { Prefs.messagesEnabled(ctx) }
    val liveOn = remember(tick) { LiveFeature.entries.count { it.isOn(ctx) } }
    Section("Raccourcis") {
        ShortcutRow(Tab.Island, "Position, taille et apparence") { goTo(Tab.Island) }
        ShortcutRow(Tab.Messages, if (messagesOn) "Aperçu activé" else "Aperçu désactivé") { goTo(Tab.Messages) }
        ShortcutRow(Tab.Live, "$liveOn sur ${LiveFeature.entries.size} activées") { goTo(Tab.Live) }
        ShortcutRow(Tab.Settings, "Mise à jour, historique, sauvegarde") { goTo(Tab.Settings) }
    }

    Section("Comment ça marche") {
        Text(
            "• Touche l'île : contrôles de la musique en cours\n" +
                "• Un message arrive : l'île s'élargit quelques secondes. Touche-la pour ouvrir la conversation\n" +
                "• Appel, minuteur, Maps, Uber… : visibles dans l'île. Touche-la pour les détails\n" +
                "• Appui long puis glisser : déplacer l'île\n" +
                "• Touche à côté : l'île se replie",
            color = Muted, fontSize = 14.sp,
        )
    }
}

@Composable
private fun ShortcutRow(tab: Tab, status: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(tab.icon, null, tint = Accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(tab.label, color = Color.White, fontSize = 15.sp)
            Text(status, color = Muted, fontSize = 13.sp)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Muted)
    }
}

@Composable
private fun RestrictedHelp() {
    val ctx = LocalContext.current
    Section("Réglage bloqué (« paramètre restreint ») ?") {
        Text(
            "Si l'appli est installée hors Play Store, Android peut bloquer ces réglages. " +
                "Ouvre les infos de l'appli, menu ⋮ en haut à droite, puis « Autoriser les paramètres restreints ».",
            color = Muted, fontSize = 14.sp,
        )
        TextButton(onClick = {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}"))
            )
        }) { Text("Infos de l'appli") }
    }
}

@Composable
private fun SettingsTab(tick: Int, onGuide: () -> Unit) {
    Section("Guide de démarrage") {
        Text(
            "Revoir les explications et vérifier chaque autorisation (île, notifications, batterie…).",
            color = Muted, fontSize = 14.sp,
        )
        OutlinedButton(onClick = onGuide) { Text("Revoir le guide") }
    }
    UpdateSection(tick)
    CrashSection()
    BatterySection(tick)
    HistorySection()
    BackupSection()
    RestrictedHelp()
    Section("À propos") {
        Text(
            "Island est une appli libre (licence GPL v3). Tes messages et notifications " +
                "ne sont envoyés nulle part : tout reste sur ton téléphone.",
            color = Muted, fontSize = 14.sp,
        )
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

    Section("Placement automatique") {
        Text(
            if (spot.detected) "✓ $phone : caméra trouvée, l'île se place toute seule dessus."
            else "$phone : ce téléphone n'indique pas où est sa caméra. L'île est centrée en haut ; ajuste-la ci-dessous.",
            color = if (spot.detected) Ok else Muted, fontSize = 14.sp,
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
        if (adjust != PillAdjust()) {
            TextButton(onClick = { Prefs.resetAdjust(ctx) }) { Text("Remettre la position automatique") }
        }
    }

    Section("Plein écran") {
        val hideFs by Prefs.hideInFullscreen.collectAsState()
        ToggleRow("Cacher l'île pendant une vidéo ou un jeu en plein écran", null, hideFs, enabled = true) {
            Prefs.setHideInFullscreen(ctx, it)
        }
    }

    Section("Gestes") {
        val iphone by Prefs.iphoneGestures.collectAsState()
        ToggleRow("Gestes comme sur iPhone", null, iphone, enabled = true) {
            Prefs.setIphoneGestures(ctx, it)
        }
        Text(
            if (iphone) "Toucher la pilule ouvre l'appli (Maps, Spotify…). Appui long : la grande vue avec les boutons. " +
                "Appui long puis glisser : déplacer l'île."
            else "Toucher la pilule ouvre la grande vue. Appui long puis glisser : déplacer l'île.",
            color = Muted, fontSize = 13.sp,
        )
    }

    Section("Plusieurs activités en même temps") {
        val swipe by Prefs.swipeSwitch.collectAsState()
        ToggleRow("Glisser sur la pilule pour passer d'une activité à l'autre", null, swipe, enabled = true) {
            Prefs.setSwipeSwitch(ctx, it)
        }
        Text(
            "Musique + minuteur, Maps… : glisse à gauche ou à droite sur la pilule. " +
                "Les petits points en bas de la pilule montrent combien d'activités tournent et laquelle est affichée.",
            color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        val bubbleOn by Prefs.bubble.collectAsState()
        ToggleRow("Deuxième activité dans une petite bulle", null, bubbleOn, enabled = true) {
            Prefs.setBubble(ctx, it)
        }
        Text(
            "Comme sur iPhone : la pilule montre la plus importante, et la suivante attend dans une bulle à droite. " +
                "Toucher la bulle ouvre son appli (ou sa grande vue sans les gestes iPhone).",
            color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        Button(
            onClick = { com.maitre.island.demo.IslandDemo.several(ctx) },
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Accent),
        ) { Text("Tester avec 3 activités") }
        Text("Minuteur, Maps et sport pendant 45 secondes. Lance aussi de la musique pour avoir 4 pages.", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        val hideFg by Prefs.hideForeground.collectAsState()
        ToggleRow("Ne pas répéter ce qui vient de l'appli ouverte", null, hideFg, enabled = true) {
            Prefs.setHideForeground(ctx, it)
        }
        Text(
            "Exemple : dans Maps, le guidage quitte la pilule et revient quand tu sors de Maps. " +
                "Un message reçu dans l'appli que tu utilises ne s'affiche pas non plus.",
            color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(8.dp))
        val hideHu by Prefs.hideHeadsUp.collectAsState()
        ToggleRow("Masquer la notif système quand l'île l'affiche", null, hideHu, enabled = true) {
            Prefs.setHideHeadsUp(ctx, it)
        }
        Text(
            "La bannière d'Android qui descend en haut de l'écran est rangée tout de suite : " +
                "elle ne fait plus doublon avec l'île. La notification reste dans le volet.",
            color = Muted, fontSize = 13.sp,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Pour ne plus jamais voir la bannière d'une appli, coupe ses pop-up dans Android " +
                "(aussi possible depuis la page de chaque appli dans l'onglet Messages ou Activités).",
            color = Muted, fontSize = 13.sp,
        )
        PopupButtons(emptyList())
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

    Section("Aperçu des messages") {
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
    // ⚙ toujours touchable (même appli coupée) : ses réglages restent à 3 appuis de l'accueil.
    ToggleRow(label, icon, checked, enabled = enabled && installed, optionsEnabled = installed, onOptions = onOptions) {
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
    optionsEnabled: Boolean = enabled,
    onChange: (Boolean) -> Unit,
) {
    val canOpen = onOptions != null && optionsEnabled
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
    val anchors = LocalSectionAnchors.current
    val lit = LocalHighlightedSection.current == title
    val bg by animateColorAsState(if (lit) Accent.copy(alpha = 0.28f) else Card, label = "section")
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (anchors != null) Modifier.onGloballyPositioned { anchors[title] = it.positionInRoot().y } else Modifier)
            .background(bg, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, color = Color.White, fontWeight = FontWeight.SemiBold)
        content()
    }
}

internal fun isAccessibilityEnabled(ctx: Context): Boolean {
    val me = ComponentName(ctx, IslandService::class.java)
    val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return false
    return enabled.split(':').any {
        it.equals(me.flattenToString(), ignoreCase = true) || it.equals(me.flattenToShortString(), ignoreCase = true)
    }
}
