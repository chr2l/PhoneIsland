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
        if (ranking != null) {
            val r = NotificationListenerService.Ranking()
            if (ranking.getRanking(sbn.key, r) && !r.matchesInterruptionFilter()) return null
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

        if (Prefs.hideWhenLocked(ctx) && ctx.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            text = "Nouveau message"
        }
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
        )
    }

    fun forget(key: String) = synchronized(lastSeen) { lastSeen.remove(key) }

    private fun Drawable.toSmallBitmap(): Bitmap = toBitmap(128, 128, Bitmap.Config.ARGB_8888)
}
