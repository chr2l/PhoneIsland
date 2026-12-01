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

/** Apparence de l'île (indices dans les palettes de ui/IslandLook.kt). */
data class IslandStyle(
    val background: Int = 0,
    val accent: Int = 0,
    /** Contour : 0 aucun, 1 fin, 2 épais. */
    val border: Int = 0,
    val glow: Boolean = false,
    /** Arrondi des coins, de 20 % (presque carré) à 100 % (capsule). */
    val roundPct: Int = 100,
    /** Épaisseur de la pilule repliée, avant le curseur « Taille ». */
    val pillHeightDp: Int = DEFAULT_PILL_HEIGHT_DP,
    /** Animation : 0 douce, 1 rebond, 2 rapide, 3 sans. */
    val animation: Int = 0,
    val opacityPct: Int = 100,
)

const val DEFAULT_PILL_HEIGHT_DP = 36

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

    /** Glisser à gauche / à droite sur la pilule pour passer d'une activité à l'autre. */
    val swipeSwitch = MutableStateFlow(true)

    fun setSwipeSwitch(c: Context, on: Boolean) {
        swipeSwitch.value = on
        sp(c).edit().putBoolean("swipe_switch", on).apply()
    }

    /** Ne pas montrer dans la pilule ce qui vient de l'appli ouverte (Maps quand on est dans Maps…). */
    val hideForeground = MutableStateFlow(true)

    fun setHideForeground(c: Context, on: Boolean) {
        hideForeground.value = on
        sp(c).edit().putBoolean("hide_foreground", on).apply()
    }

    /** Apparence de l'île, observée en direct par l'overlay et l'aperçu. */
    val style = MutableStateFlow(IslandStyle())

    fun setStyle(c: Context, st: IslandStyle) {
        style.value = st
        sp(c).edit()
            .putInt("style_bg", st.background)
            .putInt("style_accent", st.accent)
            .putInt("style_border", st.border)
            .putBoolean("style_glow", st.glow)
            .putInt("style_round", st.roundPct)
            .putInt("style_height", st.pillHeightDp)
            .putInt("style_anim", st.animation)
            .putInt("style_opacity", st.opacityPct)
            .apply()
    }

    fun resetStyle(c: Context) = setStyle(c, IslandStyle())

    fun load(c: Context) {
        val p = sp(c)
        val d = IslandStyle()
        style.value = IslandStyle(
            p.getInt("style_bg", d.background),
            p.getInt("style_accent", d.accent),
            p.getInt("style_border", d.border),
            p.getBoolean("style_glow", d.glow),
            p.getInt("style_round", d.roundPct),
            p.getInt("style_height", d.pillHeightDp),
            p.getInt("style_anim", d.animation),
            p.getInt("style_opacity", d.opacityPct),
        )
        hideInFullscreen.value = p.getBoolean("hide_fullscreen", true)
        swipeSwitch.value = p.getBoolean("swipe_switch", true)
        hideForeground.value = p.getBoolean("hide_foreground", true)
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
