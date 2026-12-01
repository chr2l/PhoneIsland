package com.maitre.island.ui

import com.maitre.island.live.LiveActivity
import com.maitre.island.media.MediaState

/** Clé de la « page » musique dans la pilule (les autres pages ont la clé de leur activité). */
const val MEDIA_SLOT = "media"

/**
 * Les « pages » de la pilule quand plusieurs choses tournent en même temps
 * (minuteur, Maps, musique…) : on glisse à gauche / à droite pour passer de l'une à l'autre.
 */
data class PillSlots(
    val keys: List<String> = emptyList(),
    val index: Int = 0,
    /** Activité affichée (null si c'est la musique ou rien). */
    val live: LiveActivity? = null,
    /** Sens du dernier glissement : 1 = page suivante, -1 = précédente (pour l'animation). */
    val dir: Int = 1,
) {
    val count: Int get() = keys.size
    val key: String get() = keys.getOrNull(index) ?: ""
    val showsMedia: Boolean get() = key == MEDIA_SLOT
}

/** Activités d'abord (dans l'ordre d'importance), puis la musique. Un appel qui sonne passe toujours devant. */
fun pillSlots(lives: List<LiveActivity>, media: MediaState?, selected: String?, dir: Int = 1): PillSlots {
    val keys = lives.map { it.key } + listOfNotNull(MEDIA_SLOT.takeIf { media != null })
    if (keys.isEmpty()) return PillSlots(dir = dir)
    val idx = if (lives.firstOrNull()?.ringing == true) 0 else keys.indexOf(selected).takeIf { it >= 0 } ?: 0
    return PillSlots(keys, idx, lives.firstOrNull { it.key == keys[idx] }, dir)
}
