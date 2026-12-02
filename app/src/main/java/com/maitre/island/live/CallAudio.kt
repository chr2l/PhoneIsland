package com.maitre.island.live

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Boutons Muet et Haut-parleur pendant un appel.
 * Si la notification d'appel a ses propres boutons, on les utilise ; sinon on règle le son
 * directement (permission « modifier les réglages audio », sans demande à l'utilisateur).
 */
object CallAudio {
    private val _muted = MutableStateFlow(false)
    val muted: StateFlow<Boolean> = _muted

    private val _speaker = MutableStateFlow(false)
    val speaker: StateFlow<Boolean> = _speaker

    private fun am(c: Context) = c.getSystemService(AudioManager::class.java)

    /** Relit l'état réel (au début d'un appel). */
    fun refresh(c: Context) = runCatching {
        val am = am(c)
        _muted.value = am.isMicrophoneMute
        _speaker.value = isSpeakerOn(am)
    }

    fun toggleMute(c: Context) = runCatching {
        val am = am(c)
        am.isMicrophoneMute = !am.isMicrophoneMute
        _muted.value = am.isMicrophoneMute
    }

    /** L'appli Téléphone a fait le changement elle-même (bouton de sa notification) : on suit. */
    fun flipMute() { _muted.value = !_muted.value }
    fun flipSpeaker() { _speaker.value = !_speaker.value }

    @Suppress("DEPRECATION")
    fun toggleSpeaker(c: Context) = runCatching {
        val am = am(c)
        val on = !isSpeakerOn(am)
        if (Build.VERSION.SDK_INT >= 31) {
            if (on) {
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    ?.let { am.setCommunicationDevice(it) }
            } else {
                am.clearCommunicationDevice()
            }
        } else {
            am.isSpeakerphoneOn = on
        }
        _speaker.value = isSpeakerOn(am)
    }

    /** Fin d'appel : on remet le micro en marche pour le prochain appel. */
    fun reset(c: Context) {
        if (_muted.value) runCatching { am(c).isMicrophoneMute = false }
        _muted.value = false
        _speaker.value = false
    }

    @Suppress("DEPRECATION")
    private fun isSpeakerOn(am: AudioManager): Boolean =
        if (Build.VERSION.SDK_INT >= 31) am.communicationDevice?.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
        else am.isSpeakerphoneOn
}
