package com.maitre.island.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maitre.island.live.LiveFeature
import com.maitre.island.messages.MessageSources
import java.text.Normalizer

/*
 * Règle des 3 clics : chaque réglage doit être à 3 appuis maximum de l'écran d'accueil.
 * - Onglet + interrupteur = 2 appuis. Onglet + ⚙ d'une appli + réglage = 3 appuis.
 * - La recherche de l'accueil mène directement à la bonne carte (ou à la page de l'appli),
 *   et la carte s'allume un instant pour la repérer.
 */

/** Où mène un résultat : un onglet (et une carte), ou la page ⚙ d'une appli ou activité. */
internal sealed interface SearchDest {
    data class InTab(val tab: Tab, val section: String?) : SearchDest
    data class InPage(val target: OptionsTarget, val section: String?) : SearchDest
}

internal data class SearchHit(val label: String, val where: String, val dest: SearchDest, val keywords: String = "")

/** Positions des cartes (titre → y à l'écran), pour faire défiler jusqu'à l'une d'elles. */
internal val LocalSectionAnchors = staticCompositionLocalOf<MutableMap<String, Float>?> { null }

/** Titre de la carte à faire briller un instant (celle qu'on vient de chercher). */
internal val LocalHighlightedSection = compositionLocalOf<String?> { null }

private val SearchMuted = Color(0xFF9A9A9A)

private fun tab(tab: Tab, section: String?, label: String, keywords: String = "") =
    SearchHit(label, tab.label + (section?.let { " › $it" } ?: ""), SearchDest.InTab(tab, section), keywords)

/** Réglages communs à toutes les applis : on mène à la liste, il reste à toucher le ⚙ de l'appli. */
private fun perApp(label: String, keywords: String = "") =
    SearchHit(label, "Messages ou Activités › ⚙ de l'appli", SearchDest.InTab(Tab.Messages, "Aperçu des messages"), keywords)

/** Réglage de la page ⚙ « Sport et musculation ». */
private fun workout(section: String, label: String, keywords: String) =
    SearchHit(label, "Activités › Sport et musculation ⚙", SearchDest.InPage(OptionsTarget.Live(LiveFeature.Workout), section), keywords)

/** Tous les réglages fixes de l'appli. Les applis et activités sont ajoutées à part (voir [searchHits]). */
private val STATIC_HITS = listOf(
    tab(Tab.Home, "Afficher l'île", "Autoriser l'accessibilité", "permission service afficher"),
    tab(Tab.Home, "Lire les notifications", "Autoriser l'accès aux notifications", "permission"),
    tab(Tab.Settings, "Guide de démarrage", "Revoir le guide", "aide premier lancement autorisations tutoriel"),

    tab(Tab.Island, "Placement automatique", "Position gauche / droite", "decaler deplacer centrer camera x"),
    tab(Tab.Island, "Placement automatique", "Position haut / bas", "decaler deplacer camera y"),
    tab(Tab.Island, "Placement automatique", "Taille de l'île (tout)", "zoom agrandir reduire echelle"),
    tab(Tab.Island, "Placement automatique", "Remettre la position automatique", "reinitialiser"),
    tab(Tab.Island, "Plein écran", "Cacher l'île en plein écran", "video jeu masquer"),
    tab(Tab.Island, "Gestes", "Gestes comme sur iPhone", "toucher appui long ouvrir appli"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Glisser pour changer d'activité", "swipe points"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Deuxième activité dans une bulle", "bulle"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Tester avec 3 activités", "demo essai"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Ne pas répéter l'appli ouverte", "premier plan doublon"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Masquer la notif système (bannière)", "heads up banniere doublon"),
    tab(Tab.Island, "Plusieurs activités en même temps", "Couper les pop-up d'Android", "banniere popup"),
    tab(Tab.Island, "Aperçu", "Apparence par défaut", "reinitialiser style"),
    tab(Tab.Island, "Taille", "Largeur et hauteur de l'île", "dimension grande petite ouverte fermee"),
    tab(Tab.Island, "Couleurs et forme", "Couleur de l'île", "fond noir"),
    tab(Tab.Island, "Couleurs et forme", "Couleur d'accent", "couleur"),
    tab(Tab.Island, "Couleurs et forme", "Contour", "bordure"),
    tab(Tab.Island, "Couleurs et forme", "Halo lumineux", "lumiere ombre glow"),
    tab(Tab.Island, "Couleurs et forme", "Animation", "vitesse rebond"),
    tab(Tab.Island, "Couleurs et forme", "Arrondi des coins", "forme"),
    tab(Tab.Island, "Couleurs et forme", "Opacité", "transparence"),
    tab(Tab.Island, "Boutons et barre de progression", "Forme des boutons", "lecture decrocher"),
    tab(Tab.Island, "Boutons et barre de progression", "Barre de progression", "musique avancer"),

    tab(Tab.Messages, "Aperçu des messages", "Activer l'aperçu des messages", "sms whatsapp"),
    tab(Tab.Messages, "Aperçu des messages", "Masquer le texte si verrouillé", "confidentialite prive ecran verrouille"),
    tab(Tab.Messages, "Aperçu des messages", "Choisir les applis de messagerie", "sms whatsapp"),
    perApp("Durée d'affichage", "secondes temps"),
    perApp("Ce que l'île affiche (texte, expéditeur)", "masquer cacher prive contenu"),
    perApp("Photo du contact", "avatar image"),
    perApp("Messages de groupe", "groupe"),
    perApp("Petite vibration", "vibrer"),
    perApp("Toucher l'aperçu ouvre la conversation", "ouvrir"),
    perApp("Fond de l'île par appli", "couleur image fond"),
    perApp("Petit indicateur à droite", "icone nom animation camera"),
    perApp("Couper les pop-up d'une appli", "banniere popup"),

    tab(Tab.Live, "Activités", "Choisir les activités", "appels minuteur maps uber"),
    workout("Affichage de la séance", "Gauche de la pilule (série, avancée, durée)", "hevy strong jefit muscu sport serie exercice"),
    workout("Affichage de la séance", "Repos fini : reps × poids", "hevy muscu repetitions kilo charge"),
    workout("Affichage de la séance", "Repos fini : ouvrir l'île pour valider", "hevy muscu valider serie chrono minuteur"),
    workout("Ce que l'île lit", "Ce que l'île lit dans la notif de sport", "hevy diagnostic copier notification"),

    tab(Tab.Settings, "Mise à jour", "Mettre à jour l'appli", "version installer nouvelle"),
    tab(Tab.Settings, "Batterie", "Économie de batterie", "consommation eco animations"),
    tab(Tab.Settings, "Batterie", "Utilisation de la batterie", "consommation android"),
    tab(Tab.Settings, "Plantages", "Rapports de plantage", "crash bug erreur envoyer journal"),
    tab(Tab.Settings, "Plantages", "Simuler un plantage", "crash test"),
    tab(Tab.Settings, "Historique des notifications", "Historique des notifications", "anciennes effacees retrouver"),
    tab(Tab.Settings, "Sauvegarder les réglages", "Sauvegarder / restaurer les réglages", "backup fichier export import"),
    tab(Tab.Settings, "Réglage bloqué (« paramètre restreint ») ?", "Paramètre restreint bloqué", "autoriser infos appli"),
    tab(Tab.Settings, "À propos", "À propos, licence", "agpl gpl confidentialite"),
)

/** Tous les résultats possibles : réglages fixes + une entrée par messagerie et par activité. */
private fun searchHits(): List<SearchHit> {
    val apps = (MessageSources.known + MessageSources.others).map {
        SearchHit(it.label, "Messages › ⚙", SearchDest.InPage(OptionsTarget.Message(it, null), null), "messagerie")
    }
    val live = LiveFeature.entries.map { f ->
        val dest = if (f.hasOptions) SearchDest.InPage(OptionsTarget.Live(f), null)
        else SearchDest.InTab(Tab.Live, "Activités")
        SearchHit(f.label, if (f.hasOptions) "Activités › ⚙" else "Activités", dest, f.description)
    }
    val music = SearchHit("Musique", "Activités › ⚙", SearchDest.InPage(OptionsTarget.Music, null), "spotify deezer pochette")
    return STATIC_HITS + apps + music + live
}

private fun norm(s: String): String =
    Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/** Champ « Chercher un réglage » de l'accueil. Toucher un résultat y mène directement. */
@Composable
internal fun SettingsSearchBox(onGo: (SearchDest) -> Unit) {
    val focus = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val all = remember { searchHits() }
    val hits = remember(query) {
        val words = norm(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) emptyList()
        else all.filter { h ->
            val text = norm(h.label + " " + h.where + " " + h.keywords)
            words.all { it in text }
        }.take(8)
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Chercher un réglage (couleur, WhatsApp, taille…)") },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = SearchMuted) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                    Icon(Icons.Rounded.Close, "Effacer", tint = SearchMuted)
                }
            },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedTextColor = Color.White, unfocusedTextColor = Color.White),
        )
        if (query.isNotBlank() && hits.isEmpty()) {
            Text("Aucun réglage trouvé.", color = SearchMuted, fontSize = 14.sp)
        }
        if (hits.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF161616), RoundedCornerShape(16.dp))
                    .padding(vertical = 4.dp),
            ) {
                hits.forEach { h ->
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                focus.clearFocus()
                                query = ""
                                onGo(h.dest)
                            }
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                    ) {
                        Text(h.label, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text(h.where, color = SearchMuted, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/** Petites pastilles en haut d'un onglet long : un appui fait défiler jusqu'à la carte. */
@Composable
internal fun JumpChips(items: List<Pair<String, String>>, onJump: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEach { (label, section) ->
            Text(
                label,
                color = Color.White,
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF262626))
                    .clickable { onJump(section) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
    }
}
