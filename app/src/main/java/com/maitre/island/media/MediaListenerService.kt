package com.maitre.island.media

import android.content.ComponentName
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.maitre.island.history.NotificationHistory
import com.maitre.island.live.LiveReader
import com.maitre.island.live.LiveRepository
import com.maitre.island.messages.MessageReader
import com.maitre.island.messages.MessageRepository

/**
 * L'accès aux notifications est le sésame qui permet de lire les sessions média
 * de toutes les applis (MediaSessionManager.getActiveSessions).
 * Il sert aussi à repérer les messages reçus (WhatsApp, SMS, Gmail…) pour l'aperçu dans l'île.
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
        // Activités déjà en cours (minuteur lancé, appel…) avant que l'île démarre.
        runCatching { activeNotifications }.getOrNull()?.forEach { LiveReader.onPosted(this, it) }
    }

    override fun onListenerDisconnected() {
        com.maitre.island.crash.CrashLog.note(
            this,
            "Lecture des notifications coupée",
            "Android a déconnecté l'accès aux notifications : musique, messages et activités ne s'affichent plus. " +
                "Si tu ne l'as pas coupé toi-même, redémarre le téléphone ou réactive l'accès dans l'onglet Accueil.",
        )
        sessions?.removeOnActiveSessionsChangedListener(listener)
        sessions = null
        MediaRepository.setControllers(emptyList<MediaController>())
        LiveRepository.clear()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification, rankingMap: NotificationListenerService.RankingMap?) {
        LiveReader.onPosted(this, sbn)
        runCatching { MessageReader.read(this, sbn, rankingMap) }.getOrNull()?.let(MessageRepository::post)
        runCatching { NotificationHistory.record(this, sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        MessageReader.forget(sbn.key)
        LiveReader.onRemoved(sbn.key)
        MessageRepository.removed(sbn.key)
    }
}
