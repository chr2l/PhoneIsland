package com.maitre.island.media

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class MediaState(
    val packageName: String,
    val title: String,
    val artist: String,
    val art: Bitmap?,
    val isPlaying: Boolean,
    val positionMs: Long,
    val positionUpdatedAt: Long,
    val speed: Float,
    val durationMs: Long,
) {
    /** Position estimée maintenant (la session ne la pousse pas en continu). */
    fun livePosition(): Long {
        if (!isPlaying) return positionMs
        val elapsed = SystemClock.elapsedRealtime() - positionUpdatedAt
        return (positionMs + elapsed * speed).toLong().coerceIn(0, durationMs.coerceAtLeast(0))
    }
}

/** Source unique de vérité pour le média en cours, alimentée par MediaListenerService. */
object MediaRepository {
    private val _state = MutableStateFlow<MediaState?>(null)
    val state: StateFlow<MediaState?> = _state

    private var controller: MediaController? = null

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() = setControllers(emptyList())
    }

    /** Choisit la session qui joue, sinon la plus récente. */
    fun setControllers(controllers: List<MediaController>) {
        val best = controllers.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING }
            ?: controllers.firstOrNull()
        if (best?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = best
            best?.registerCallback(callback)
        }
        refresh()
    }

    private fun refresh() {
        val c = controller
        val meta = c?.metadata
        if (c == null || meta == null) {
            _state.value = null
            return
        }
        val pb = c.playbackState
        val title = meta.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = meta.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: meta.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST).orEmpty()
        val newArt = meta.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta.getBitmap(MediaMetadata.METADATA_KEY_ART)
        // Même morceau, même pochette : on garde l'ancienne image. Sinon chaque pause / avance
        // recalculerait sa couleur dominante et redessinerait la pochette pour rien.
        val old = _state.value
        val art = if (old != null && newArt != null && old.art != null && old.packageName == c.packageName &&
            old.title == title && old.artist == artist &&
            old.art.width == newArt.width && old.art.height == newArt.height
        ) old.art else newArt
        val next = MediaState(
            packageName = c.packageName,
            title = title,
            artist = artist,
            art = art,
            isPlaying = pb?.state == PlaybackState.STATE_PLAYING,
            positionMs = pb?.position ?: 0,
            positionUpdatedAt = pb?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            speed = pb?.playbackSpeed ?: 1f,
            durationMs = meta.getLong(MediaMetadata.METADATA_KEY_DURATION),
        )
        // Rien n'a changé (l'appli renvoie souvent le même état) : l'île n'est pas redessinée.
        if (next != old) _state.value = next
    }

    fun playPause() {
        val c = controller ?: return
        if (c.playbackState?.state == PlaybackState.STATE_PLAYING) c.transportControls.pause()
        else c.transportControls.play()
    }

    fun next() = controller?.transportControls?.skipToNext()
    fun previous() = controller?.transportControls?.skipToPrevious()
    fun seekTo(ms: Long) = controller?.transportControls?.seekTo(ms)
}
