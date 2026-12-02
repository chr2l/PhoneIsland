package com.maitre.island.live

import android.content.Context

/** Réglages de l'activité « Sport et musculation » (page ⚙), valables pour Hevy, Strong, JEFIT… */
object WorkoutPrefs {
    /** Ce que montre la gauche de la pilule repliée. */
    val LEFT_CHOICES = listOf("Icône", "Avancée séance", "N° de série", "Durée séance")
    const val LEFT_ICON = 0
    const val LEFT_SESSION = 1
    const val LEFT_SET = 2
    const val LEFT_DURATION = 3

    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun left(c: Context) = sp(c).getInt("live_workout_left", LEFT_SET)
    fun setLeft(c: Context, v: Int) = sp(c).edit().putInt("live_workout_left", v).apply()

    /** Repos fini : afficher « 8 × 60 kg » (série suivante) à droite. */
    fun nextAfterRest(c: Context) = sp(c).getBoolean("live_workout_next", true)
    fun setNextAfterRest(c: Context, on: Boolean) = sp(c).edit().putBoolean("live_workout_next", on).apply()

    /** Repos fini : l'île s'ouvre en grand quelques secondes pour valider la série. */
    fun openAtRestEnd(c: Context) = sp(c).getBoolean("live_workout_pop", true)
    fun setOpenAtRestEnd(c: Context, on: Boolean) = sp(c).edit().putBoolean("live_workout_pop", on).apply()
}
