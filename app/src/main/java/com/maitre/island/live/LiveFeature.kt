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

    fun isOn(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE).getBoolean(key, true)

    fun set(c: Context, on: Boolean) =
        c.getSharedPreferences("island", Context.MODE_PRIVATE).edit().putBoolean(key, on).apply()
}
