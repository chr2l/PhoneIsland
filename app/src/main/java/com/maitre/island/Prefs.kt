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
    /** Hauteur de la pilule fermée, avant le curseur « Taille ». */
    val pillHeightDp: Int = DEFAULT_PILL_HEIGHT_DP,
    /** Animation : 0 douce, 1 rebond, 2 rapide, 3 sans. */
    val animation: Int = 0,
    val opacityPct: Int = 100,
    /** Largeur de la pilule fermée sans rien en cours, puis avec musique ou activité. */
    val idleWidthDp: Int = 84,
    val wideWidthDp: Int = 150,
    /** Largeur de l'île ouverte. */
    val openWidthDp: Int = 330,
    /** Hauteur de l'île ouverte : 0 compacte, 1 normale, 2 aérée. */
    val openSpacing: Int = 1,
    /**
     * Fond selon ce qui est affiché : 0 couleur de l'île, 1 couleur de l'image, 2 aucun fond.
     * Anciens réglages par catégorie : servent de valeur par défaut quand une activité n'a pas son propre fond.
     */
    val bgMusic: Int = 0,
    val bgMessage: Int = 0,
    val bgCall: Int = 0,
    val bgLive: Int = 0,
    /** Gros boutons (lecture, décrocher…) : 0 ronds, 1 carrés arrondis, 2 sans fond. */
    val buttonShape: Int = 0,
    /** Barre de progression : 0 curseur, 1 barre fine, 2 barre épaisse. */
    val progressStyle: Int = 0,
    /** Fond choisi dans la page de chaque activité (clés de BgItem). */
    val bgItems: Map<String, Int> = emptyMap(),
) {
    fun bgFor(item: String, fallback: Int): Int = bgItems[item] ?: fallback

    /** Ce qui se règle dans l'onglet Île (sans les fonds par activité). */
    fun withoutActivityBackgrounds() = copy(bgMusic = 0, bgMessage = 0, bgCall = 0, bgLive = 0, bgItems = emptyMap())
}

/** Clés des fonds par activité : la musique, chaque messagerie, chaque activité en direct. */
object BgItem {
    const val MUSIC = "music"
    fun message(sourceId: String) = "msg:$sourceId"
    fun live(featureKey: String) = "live:$featureKey"
}

private const val BG_ITEM_PREFIX = "style_bgx_"

const val DEFAULT_PILL_HEIGHT_DP = 30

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

    /** Économie de batterie : les petites animations en boucle de l'île restent immobiles. */
    val eco = MutableStateFlow(false)

    fun setEco(c: Context, on: Boolean) {
        eco.value = on
        sp(c).edit().putBoolean("eco_mode", on).apply()
    }

    /** Quand l'île montre une notification, on range la bannière système qui s'affiche en double (elle reste dans le volet). */
    val hideHeadsUp = MutableStateFlow(true)

    fun setHideHeadsUp(c: Context, on: Boolean) {
        hideHeadsUp.value = on
        sp(c).edit().putBoolean("hide_heads_up", on).apply()
    }

    /** Deux activités ou plus : la suivante dans une petite bulle séparée à droite de la pilule. */
    val bubble = MutableStateFlow(true)

    fun setBubble(c: Context, on: Boolean) {
        bubble.value = on
        sp(c).edit().putBoolean("second_bubble", on).apply()
    }

    /** Gestes comme sur iPhone : toucher la pilule ouvre l'appli, appui long ouvre la grande vue. */
    val iphoneGestures = MutableStateFlow(true)

    fun setIphoneGestures(c: Context, on: Boolean) {
        iphoneGestures.value = on
        sp(c).edit().putBoolean("iphone_gestures", on).apply()
    }

    /** Apparence de l'île, observée en direct par l'overlay et l'aperçu. */
    val style = MutableStateFlow(IslandStyle())

    fun setStyle(c: Context, st: IslandStyle) {
        style.value = st
        val e = sp(c).edit()
        STYLE_INTS.forEach { (key, get) -> e.putInt(key, get(st)) }
        sp(c).all.keys.filter { it.startsWith(BG_ITEM_PREFIX) }.forEach { e.remove(it) }
        st.bgItems.forEach { (item, mode) -> e.putInt(BG_ITEM_PREFIX + item, mode) }
        e.putBoolean("style_glow", st.glow).remove("style_height").apply()
    }

    /** Clé de sauvegarde de chaque réglage entier de l'apparence. */
    private val STYLE_INTS: List<Pair<String, (IslandStyle) -> Int>> = listOf(
        "style_bg" to { it.background },
        "style_accent" to { it.accent },
        "style_border" to { it.border },
        "style_round" to { it.roundPct },
        "style_pill_h" to { it.pillHeightDp },
        "style_anim" to { it.animation },
        "style_opacity" to { it.opacityPct },
        "style_idle_w" to { it.idleWidthDp },
        "style_wide_w" to { it.wideWidthDp },
        "style_open_w" to { it.openWidthDp },
        "style_open_sp" to { it.openSpacing },
        "style_bg_music" to { it.bgMusic },
        "style_bg_msg" to { it.bgMessage },
        "style_bg_call" to { it.bgCall },
        "style_bg_live" to { it.bgLive },
        "style_buttons" to { it.buttonShape },
        "style_progress" to { it.progressStyle },
    )

    /** « Revenir à l'apparence par défaut » de l'onglet Île : garde les fonds réglés dans chaque activité. */
    fun resetStyle(c: Context) {
        val cur = style.value
        setStyle(c, IslandStyle(bgMusic = cur.bgMusic, bgMessage = cur.bgMessage, bgCall = cur.bgCall, bgLive = cur.bgLive, bgItems = cur.bgItems))
    }

    /** Fond d'une seule activité (page ⚙ de l'activité). */
    fun setItemBg(c: Context, item: String, mode: Int) {
        val cur = style.value
        setStyle(c, cur.copy(bgItems = cur.bgItems + (item to mode)))
    }

    fun load(c: Context) {
        val p = sp(c)
        val d = IslandStyle()
        fun int(key: String, def: Int) = p.getInt(key, def)
        style.value = IslandStyle(
            background = int("style_bg", d.background),
            accent = int("style_accent", d.accent),
            border = int("style_border", d.border),
            glow = p.getBoolean("style_glow", d.glow),
            roundPct = int("style_round", d.roundPct),
            pillHeightDp = int("style_pill_h", d.pillHeightDp),
            animation = int("style_anim", d.animation),
            opacityPct = int("style_opacity", d.opacityPct),
            idleWidthDp = int("style_idle_w", d.idleWidthDp),
            wideWidthDp = int("style_wide_w", d.wideWidthDp),
            openWidthDp = int("style_open_w", d.openWidthDp),
            openSpacing = int("style_open_sp", d.openSpacing),
            bgMusic = int("style_bg_music", d.bgMusic),
            bgMessage = int("style_bg_msg", d.bgMessage),
            bgCall = int("style_bg_call", d.bgCall),
            bgLive = int("style_bg_live", d.bgLive),
            buttonShape = int("style_buttons", d.buttonShape),
            progressStyle = int("style_progress", d.progressStyle),
            bgItems = p.all.entries
                .filter { it.key.startsWith(BG_ITEM_PREFIX) && it.value is Int }
                .associate { it.key.removePrefix(BG_ITEM_PREFIX) to it.value as Int },
        )
        hideInFullscreen.value = p.getBoolean("hide_fullscreen", true)
        swipeSwitch.value = p.getBoolean("swipe_switch", true)
        hideForeground.value = p.getBoolean("hide_foreground", true)
        hideHeadsUp.value = p.getBoolean("hide_heads_up", true)
        eco.value = p.getBoolean("eco_mode", false)
        iphoneGestures.value = p.getBoolean("iphone_gestures", true)
        bubble.value = p.getBoolean("second_bubble", true)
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
