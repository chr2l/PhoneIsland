package com.maitre.island.messages

import android.app.PendingIntent
import android.app.RemoteInput
import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Un message reçu, prêt à s'afficher dans l'île. */
data class IncomingMessage(
    val id: Long,
    /** Clé de la notification Android, pour retirer l'aperçu si elle disparaît. */
    val key: String,
    val packageName: String,
    val appName: String,
    val sender: String,
    val text: String,
    /** Photo du contact si l'appli la fournit. */
    val avatar: Bitmap?,
    /** Icône de l'appli (WhatsApp, Gmail…). */
    val appIcon: Bitmap?,
    /** Ouvre la conversation quand on touche l'aperçu. */
    val open: PendingIntent?,
    /** Durée d'affichage de l'aperçu, réglable par appli. */
    val showMs: Long = 6000L,
    /** Petite vibration quand l'aperçu s'ouvre. */
    val vibrate: Boolean = false,
    /** Toucher l'aperçu ouvre la conversation (sinon il se referme simplement). */
    val tapOpens: Boolean = true,
    /** Réponses en un geste (« 👍 », « Ok »…), envoyées sans ouvrir l'appli. */
    val quickReply: QuickReply? = null,
    /** Autres boutons de la notification : J'aime, Archiver, Marquer comme lu… */
    val actions: List<MessageAction> = emptyList(),
    /** Code de vérification trouvé dans le message (SMS de la banque…), copié en un tap. */
    val otp: String? = null,
)

/** Bouton repris de la notification d'un message. */
data class MessageAction(val label: String, val intent: PendingIntent)

/** Le champ « Répondre » de la notification, et les réponses toutes prêtes à proposer. */
class QuickReply(val intent: PendingIntent, val inputs: Array<RemoteInput>, val suggestions: List<String>)

/** Ce que l'utilisateur touche sous l'aperçu d'un message. */
sealed interface MessageTap {
    data class Reply(val text: String) : MessageTap
    data class Action(val action: MessageAction) : MessageTap
    data class CopyCode(val code: String) : MessageTap
}

/** Dernier message reçu, alimenté par MediaListenerService, lu par l'île. */
object MessageRepository {
    private val _current = MutableStateFlow<IncomingMessage?>(null)
    val current: StateFlow<IncomingMessage?> = _current

    private var nextId = 0L

    fun post(message: IncomingMessage) {
        _current.value = message.copy(id = ++nextId)
    }

    fun dismiss(id: Long? = null) {
        if (id == null || _current.value?.id == id) _current.value = null
    }

    /** La notification a été lue ou effacée ailleurs : inutile de la montrer encore. */
    fun removed(key: String) {
        if (_current.value?.key == key) _current.value = null
    }
}
