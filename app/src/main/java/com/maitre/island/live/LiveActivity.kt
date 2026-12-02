package com.maitre.island.live

import android.app.PendingIntent
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Types d'activités « en direct » lues dans les notifications. */
/** L'ordre compte : en premier, le plus important (affiché si plusieurs activités en même temps). */
enum class LiveKind { Call, Alarm, Navigation, Timer, Workout, Ride, Grocery, Payment, Assistant, Stopwatch, Backup, Download }

/** Un bouton repris de la notification (Répéter, Arrêter, Annuler…). */
data class LiveAction(val label: String, val intent: PendingIntent)

/** Une activité en cours, affichée dans la pilule tant que la notification existe. */
data class LiveActivity(
    val key: String,
    val kind: LiveKind,
    val packageName: String,
    val title: String,
    val text: String,
    /** Texte court pour la pilule repliée (distance, temps d'arrivée…). */
    val short: String = "",
    /** Photo du contact, flèche de direction Maps… */
    val image: Bitmap? = null,
    /** Heure (System.currentTimeMillis) de départ d'un chrono, ou de fin d'un compte à rebours. */
    val chronoBase: Long? = null,
    val countDown: Boolean = false,
    /** 0..1, ou -1 si la progression est inconnue (téléchargement qui démarre). */
    val progress: Float? = null,
    /** Appel entrant qui sonne, ou alarme qui sonne : l'île s'ouvre toute seule. */
    val ringing: Boolean = false,
    val answer: PendingIntent? = null,
    val decline: PendingIntent? = null,
    /** Boutons Muet / Haut-parleur de la notification d'appel, s'il y en a (sinon l'île règle le son elle-même). */
    val mute: PendingIntent? = null,
    val speaker: PendingIntent? = null,
    val actions: List<LiveAction> = emptyList(),
    val open: PendingIntent? = null,
    /** Activité passagère (réponse d'IA prête, commande drive prête…) : disparaît à cette heure, ou quand on la ferme. */
    val until: Long? = null,
    /** L'île s'ouvre quelques secondes à l'arrivée, comme pour un message. */
    val pop: Boolean = false,
)

/** Petites animations passagères (quelques secondes). */
enum class AlertKind { Charging, Bluetooth, Ringer, BatteryLow, Wifi, Vpn, Hotspot, Flashlight }

data class IslandAlert(
    val id: Long,
    val kind: AlertKind,
    val title: String,
    val text: String = "",
    /** Pourcentage de batterie (téléphone ou écouteurs), si connu. */
    val level: Int? = null,
    /** Pour le mode sonnerie : 0 silencieux, 1 vibreur, 2 sonnerie (valeurs d'AudioManager). */
    val ringerMode: Int = 2,
    /** Identifiant de l'appareil Bluetooth, pour mettre à jour sa batterie. */
    val device: String? = null,
    /** Wi-Fi / VPN / partage / lampe : allumé (vrai) ou coupé (faux). */
    val on: Boolean = true,
)

/** Activités en cours + alerte passagère, alimentées par les notifications et le système. */
object LiveRepository {
    private val all = LinkedHashMap<String, LiveActivity>()

    private val _current = MutableStateFlow<LiveActivity?>(null)
    /** L'activité la plus importante du moment (ordre de LiveKind : appel > alarme > Maps > minuteur…). */
    val current: StateFlow<LiveActivity?> = _current

    private val _list = MutableStateFlow<List<LiveActivity>>(emptyList())
    /** Toutes les activités en cours, de la plus importante à la moins importante (pour glisser de l'une à l'autre). */
    val list: StateFlow<List<LiveActivity>> = _list

    private val _alert = MutableStateFlow<IslandAlert?>(null)
    val alert: StateFlow<IslandAlert?> = _alert

    private var nextAlertId = 0L

    @Synchronized
    fun put(a: LiveActivity) {
        all[a.key] = a
        pick()
    }

    /** Retire les activités passagères arrivées à expiration. */
    @Synchronized
    fun expire(now: Long = System.currentTimeMillis()) {
        if (all.values.removeAll { it.until != null && it.until <= now }) pick()
    }

    @Synchronized
    fun remove(key: String) {
        if (all.remove(key) != null) pick()
    }

    @Synchronized
    fun removeWhere(test: (String) -> Boolean) {
        if (all.keys.removeAll(test)) pick()
    }

    /** Retire les activités qui répondent au test ; renvoie leurs clés. */
    @Synchronized
    fun removeIf(test: (LiveActivity) -> Boolean): List<String> {
        val keys = all.values.filter(test).map { it.key }
        if (keys.isNotEmpty()) {
            keys.forEach { all.remove(it) }
            pick()
        }
        return keys
    }

    @Synchronized
    fun clear() {
        all.clear()
        pick()
    }

    private fun pick() {
        val sorted = all.values.sortedWith(compareBy<LiveActivity>({ if (it.ringing) 0 else 1 }, { it.kind.ordinal }))
        _list.value = sorted
        _current.value = sorted.firstOrNull()
    }

    fun showAlert(a: IslandAlert) {
        _alert.value = a.copy(id = ++nextAlertId)
    }

    /** Met à jour l'alerte affichée sans relancer son minuteur (batterie des écouteurs reçue après coup). */
    fun updateAlert(transform: (IslandAlert) -> IslandAlert?) {
        val cur = _alert.value ?: return
        transform(cur)?.let { _alert.value = it.copy(id = cur.id) }
    }

    fun dismissAlert(id: Long) {
        if (_alert.value?.id == id) _alert.value = null
    }
}

/** Ce que l'utilisateur touche dans le panneau d'une activité. */
sealed interface LiveTap {
    data object Open : LiveTap
    data object Answer : LiveTap
    data object Decline : LiveTap
    data object Mute : LiveTap
    data object Speaker : LiveTap
    /** Fermer pour de bon une activité passagère (IA, drive). */
    data object Dismiss : LiveTap
    data class Action(val action: LiveAction) : LiveTap
}
