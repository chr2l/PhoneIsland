package com.maitre.island.media

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService

/**
 * L'accès aux notifications est le sésame qui permet de lire les sessions média
 * de toutes les applis (MediaSessionManager.getActiveSessions).
 */
class MediaListenerService : NotificationListenerService() {

    private var sessions: MediaSessionManager? = null

    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        MediaRepository.setControllers(controllers.orEmpty())
    }

    override fun onListenerConnected() {
        val msm = getSystemService(MediaSessionManager::class.java)
        val me = ComponentName(this, MediaListenerService::class.java)
        msm.addOnActiveSessionsChangedListener(listener, me)
        MediaRepository.setControllers(msm.getActiveSessions(me))
        sessions = msm
    }

    override fun onListenerDisconnected() {
        sessions?.removeOnActiveSessionsChangedListener(listener)
        sessions = null
        MediaRepository.setControllers(emptyList<MediaController>())
    }
}
