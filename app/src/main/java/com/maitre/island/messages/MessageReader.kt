package com.maitre.island.messages

import android.app.KeyguardManager
import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.Drawable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.toBitmap
import com.maitre.island.Prefs
import com.maitre.island.live.LiveFeature
import com.maitre.island.live.LiveReader

/** Transforme une notification Android en message à afficher, ou null si on l'ignore. */
object MessageReader {

    /** Dernier texte vu par notification : les applis republient souvent la même chose. */
    private val lastSeen = object : LinkedHashMap<String, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 64
    }

    fun read(
        ctx: Context,
        sbn: StatusBarNotification,
        ranking: NotificationListenerService.RankingMap?,
    ): IncomingMessage? {
        if (!Prefs.messagesEnabled(ctx)) return null
        val pkg = sbn.packageName
        if (pkg == ctx.packageName) return null

        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return null
        // Appels et alarmes ont leur propre affichage (voir live/LiveReader).
        if (n.category == Notification.CATEGORY_CALL || n.category == Notification.CATEGORY_ALARM) return null
        // IA et drives de courses : affichés comme activité, pas comme message.
        if (LiveReader.ownsPackage(ctx, pkg)) return null

        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)
        val looksLikeMessage = style != null ||
            n.category == Notification.CATEGORY_MESSAGE ||
            n.category == Notification.CATEGORY_EMAIL

        val source = MessageSources.forPackage(pkg)
        val sourceId = source?.id ?: MessageSources.others.id
        if (source == null && !looksLikeMessage) return null
        if (!Prefs.sourceEnabled(ctx, sourceId)) return null
        val opts = MessageOptions.load(ctx, sourceId)

        // Ne pas déranger : si Android coupe cette notification, l'île aussi.
        var rank: NotificationListenerService.Ranking? = null
        if (ranking != null) {
            val r = NotificationListenerService.Ranking()
            if (ranking.getRanking(sbn.key, r)) {
                if (!r.matchesInterruptionFilter()) return null
                rank = r
            }
        }

        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        var sender: String
        var text: String
        var avatar: Bitmap? = null

        if (style != null) {
            val last = style.messages.lastOrNull() ?: return null
            // Pas d'expéditeur = c'est toi qui viens de répondre : rien à montrer.
            val person = last.person ?: return null
            val me = style.user
            if ((me.key != null && person.key == me.key) || (me.name != null && person.name == me.name)) return null
            val name = person.name?.toString() ?: title
            if (style.isGroupConversation && !opts.showGroups) return null
            val group = style.conversationTitle?.toString()
            sender = if (style.isGroupConversation && !group.isNullOrBlank() && group != name) "$name · $group" else name
            text = last.text?.toString().orEmpty()
            avatar = runCatching { person.icon?.loadDrawable(ctx)?.toSmallBitmap() }.getOrNull()
        } else {
            sender = title
            text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        }
        sender = sender.trim()
        text = text.trim()
        if (sender.isEmpty() && text.isEmpty()) return null

        synchronized(lastSeen) {
            val fingerprint = "$sender|$text"
            if (lastSeen[sbn.key] == fingerprint) return null
            lastSeen[sbn.key] = fingerprint
        }

        if (avatar == null && opts.showPhoto) {
            avatar = runCatching { n.getLargeIcon()?.loadDrawable(ctx)?.toSmallBitmap() }.getOrNull()
        }

        val pm = ctx.packageManager
        val appName = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
            .getOrNull() ?: source?.label ?: pkg
        val appIcon = runCatching { pm.getApplicationIcon(pkg).toSmallBitmap() }.getOrNull()

        val hidden = Prefs.hideWhenLocked(ctx) && ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked
        val otp = if (hidden) null else Otp.find("$sender $text")
        if (hidden) text = "Nouveau message"
        val withActions = !hidden && LiveFeature.QuickReplies.isOn(ctx)
        when (opts.content) {
            MessageContent.All -> Unit
            MessageContent.SenderOnly -> text = "Nouveau message"
            MessageContent.AppOnly -> {
                sender = appName
                text = "Nouveau message"
            }
        }
        if (!opts.showPhoto || opts.content == MessageContent.AppOnly) avatar = null

        return IncomingMessage(
            id = 0,
            key = sbn.key,
            packageName = pkg,
            appName = appName,
            sender = sender.ifEmpty { appName },
            text = text,
            avatar = avatar,
            appIcon = appIcon,
            open = n.contentIntent,
            showMs = opts.seconds * 1000L,
            vibrate = opts.vibrate,
            tapOpens = opts.tapOpens,
            quickReply = if (withActions) quickReply(n, rank) else null,
            actions = if (withActions) otherActions(n) else emptyList(),
            otp = otp,
        )
    }

    private val DEFAULT_REPLIES = listOf("👍", "Ok", "J'arrive")

    /** Le bouton « Répondre » de la notification (champ de texte), avec les réponses suggérées par Android. */
    private fun quickReply(n: Notification, rank: NotificationListenerService.Ranking?): QuickReply? {
        val action = n.actions.orEmpty().firstOrNull { it.actionIntent != null && it.isReply() } ?: return null
        val inputs = action.remoteInputs ?: return null
        val suggested = runCatching { rank?.smartReplies.orEmpty() }.getOrDefault(emptyList()) +
            inputs.flatMap { it.choices.orEmpty().toList() }
        val replies = suggested.map { it.toString().trim() }.filter { it.isNotEmpty() && it.length <= 24 }.distinct()
        return QuickReply(action.actionIntent, inputs, replies.ifEmpty { DEFAULT_REPLIES }.take(3))
    }

    /** Boutons sans texte à taper : J'aime, Archiver, Marquer comme lu… (le « Répondre » à texte est à part). */
    private fun otherActions(n: Notification): List<MessageAction> =
        n.actions.orEmpty()
            .filter { it.actionIntent != null && !it.isReply() && !it.title.isNullOrBlank() }
            .map { MessageAction(it.title.toString().trim(), it.actionIntent) }
            .take(2)

    private fun Notification.Action.isReply() =
        remoteInputs.orEmpty().any { it.allowFreeFormInput || !it.choices.isNullOrEmpty() }

    fun forget(key: String) = synchronized(lastSeen) { lastSeen.remove(key) }

    private fun Drawable.toSmallBitmap(): Bitmap = toBitmap(128, 128, Bitmap.Config.ARGB_8888)
}
