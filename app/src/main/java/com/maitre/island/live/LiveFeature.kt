package com.maitre.island.live

import android.content.Context

/** Chaque activité de l'île s'active ou se désactive dans l'écran de l'appli. */
enum class LiveFeature(val key: String, val label: String, val description: String) {
    Calls("live_calls", "Appels", "Appel entrant avec Décrocher / Refuser, puis la durée de l'appel."),
    Timers("live_timers", "Minuteur et chrono", "Le compte à rebours ou le chrono de l'appli Horloge reste visible."),
    Alarms("live_alarms", "Alarmes", "L'alarme qui sonne, avec Répéter et Arrêter."),
    Charging("live_charging", "Charge", "Animation et pourcentage quand tu branches le téléphone."),
    Bluetooth("live_bluetooth", "Écouteurs Bluetooth", "Nom et batterie des écouteurs à la connexion."),
    Ringer("live_ringer", "Mode silencieux", "Petite animation quand tu passes en silencieux, vibreur ou sonnerie."),
    Navigation("live_navigation", "Navigation (Maps, Waze)", "Prochaine direction et distance."),
    Rides("live_rides", "Livraisons et VTC", "Uber, Uber Eats, Deliveroo, Bolt… : le temps d'arrivée en direct."),
    Downloads("live_downloads", "Téléchargements", "La progression d'un téléchargement ou d'une installation."),
    ;

    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun isOn(c: Context) = sp(c).getBoolean(key, true)

    fun set(c: Context, on: Boolean) = sp(c).edit().putBoolean(key, on).apply()

    // ---------- Options de l'écran de détail ----------

    /** Animation passagère (quelques secondes) plutôt qu'activité qui reste dans la pilule. */
    val isAlert: Boolean get() = this == Charging || this == Bluetooth || this == Ringer

    /** Activité qui peut « sonner » et ouvrir l'île toute seule. */
    val canRing: Boolean get() = this == Calls || this == Alarms

    /** Appel ou alarme qui sonne : ouvrir l'île en grand automatiquement. */
    fun autoOpen(c: Context) = sp(c).getBoolean("${key}_autoopen", true)
    fun setAutoOpen(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_autoopen", on).apply()

    /** Toucher la pilule ouvre directement l'appli (Maps, Uber…) au lieu du panneau de détail. */
    fun tapOpensApp(c: Context) = sp(c).getBoolean("${key}_tapapp", false)
    fun setTapOpensApp(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_tapapp", on).apply()

    /** Durée d'affichage d'une animation passagère, en millisecondes. */
    fun alertMs(c: Context) = sp(c).getInt("${key}_ms", 3500)
    fun setAlertMs(c: Context, ms: Int) = sp(c).edit().putInt("${key}_ms", ms).apply()

    /** Montrer la photo (contact pour un appel, flèche ou chauffeur pour Maps / Uber). */
    fun showImage(c: Context) = sp(c).getBoolean("${key}_image", true)
    fun setShowImage(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_image", on).apply()

    /** Charge : n'afficher l'animation qu'en dessous de ce pourcentage (100 = toujours). */
    fun chargeBelow(c: Context) = sp(c).getInt("${key}_below", 100)
    fun setChargeBelow(c: Context, pct: Int) = sp(c).edit().putInt("${key}_below", pct).apply()

    companion object {
        /** Durées proposées pour les animations passagères. */
        val ALERT_DURATIONS = listOf(2000, 3500, 6000)

        fun of(kind: LiveKind): LiveFeature = when (kind) {
            LiveKind.Call -> Calls
            LiveKind.Alarm -> Alarms
            LiveKind.Navigation -> Navigation
            LiveKind.Timer, LiveKind.Stopwatch -> Timers
            LiveKind.Ride -> Rides
            LiveKind.Download -> Downloads
        }

        fun of(kind: AlertKind): LiveFeature = when (kind) {
            AlertKind.Charging -> Charging
            AlertKind.Bluetooth -> Bluetooth
            AlertKind.Ringer -> Ringer
        }
    }
}
