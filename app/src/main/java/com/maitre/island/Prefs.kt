package com.maitre.island

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

/** Décalage manuel maximum de la pilule, dans chaque direction. */
const val ADJUST_MAX_DP = 60

/** Taille par défaut de l'île (toute l'île, ouverte ou fermée). */
const val DEFAULT_SIZE_PCT = 85

/** Retouche manuelle de la pilule, par-dessus le placement automatique sur la caméra. */
data class PillAdjust(val xDp: Int = 0, val yDp: Int = 0, val sizePct: Int = DEFAULT_SIZE_PCT) {
    val scale: Float get() = sizePct / 100f
}

/** Réglages persistants (SharedPreferences privées). */
object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    /** Décalage et taille de la pilule, observés en direct par l'overlay. */
    val adjust = MutableStateFlow(PillAdjust())

    /** L'écran de réglages est ouvert : l'île affiche un contour coloré pour être visible sur fond noir. */
    val editing = MutableStateFlow(false)

    /** Cacher l'île pendant une vidéo / un média en plein écran (barre d'état masquée ou paysage). */
    val hideInFullscreen = MutableStateFlow(true)

    fun setHideInFullscreen(c: Context, on: Boolean) {
        hideInFullscreen.value = on
        sp(c).edit().putBoolean("hide_fullscreen", on).apply()
    }

    fun load(c: Context) {
        val p = sp(c)
        hideInFullscreen.value = p.getBoolean("hide_fullscreen", true)
        adjust.value = PillAdjust(p.getInt("pill_x_dp", 0), p.getInt("pill_y_dp", 0), p.getInt("island_size_pct", DEFAULT_SIZE_PCT))
    }

    fun setAdjust(c: Context, a: PillAdjust) {
        adjust.value = a
        sp(c).edit()
            .putInt("pill_x_dp", a.xDp)
            .putInt("pill_y_dp", a.yDp)
            .putInt("island_size_pct", a.sizePct)
            .remove("pill_size_pct")
            .remove("offset_dp").remove("api_key").remove("model") // anciens réglages
            .apply()
    }

    fun resetAdjust(c: Context) = setAdjust(c, PillAdjust())

    // ---------- Aperçu des messages ----------

    /** Interrupteur général de l'aperçu des messages. */
    fun messagesEnabled(c: Context) = sp(c).getBoolean("messages_on", true)
    fun setMessagesEnabled(c: Context, on: Boolean) = sp(c).edit().putBoolean("messages_on", on).apply()

    /** Une appli précise (voir MessageSources). Toutes actives par défaut, sauf « autres ». */
    fun sourceEnabled(c: Context, id: String) = sp(c).getBoolean("msg_$id", id != "others")
    fun setSourceEnabled(c: Context, id: String, on: Boolean) = sp(c).edit().putBoolean("msg_$id", on).apply()

    /** Téléphone verrouillé : on montre l'expéditeur mais pas le texte. */
    fun hideWhenLocked(c: Context) = sp(c).getBoolean("msg_hide_locked", true)
    fun setHideWhenLocked(c: Context, on: Boolean) = sp(c).edit().putBoolean("msg_hide_locked", on).apply()
}
