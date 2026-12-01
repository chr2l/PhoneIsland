package com.maitre.island.messages

import android.content.Context

/** Ce que l'aperçu montre d'un message. */
enum class MessageContent(val label: String) {
    All("Tout"),
    SenderOnly("Expéditeur seulement"),
    AppOnly("Juste l'appli"),
}

/** Durées d'affichage proposées pour l'aperçu (en secondes). */
val MESSAGE_DURATIONS = listOf(3, 6, 10)

/** Réglages propres à une messagerie (WhatsApp, SMS…), en plus de son interrupteur. */
data class MessageOptions(
    val content: MessageContent = MessageContent.All,
    val showPhoto: Boolean = true,
    val showGroups: Boolean = true,
    val seconds: Int = 6,
    val vibrate: Boolean = false,
    val tapOpens: Boolean = true,
) {
    companion object {
        private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

        fun load(c: Context, id: String): MessageOptions {
            val p = sp(c)
            val d = MessageOptions()
            return MessageOptions(
                content = MessageContent.entries.getOrNull(p.getInt("msg_${id}_content", 0)) ?: d.content,
                showPhoto = p.getBoolean("msg_${id}_photo", d.showPhoto),
                showGroups = p.getBoolean("msg_${id}_groups", d.showGroups),
                seconds = p.getInt("msg_${id}_seconds", d.seconds),
                vibrate = p.getBoolean("msg_${id}_vibrate", d.vibrate),
                tapOpens = p.getBoolean("msg_${id}_tap", d.tapOpens),
            )
        }

        fun save(c: Context, id: String, o: MessageOptions) {
            sp(c).edit()
                .putInt("msg_${id}_content", o.content.ordinal)
                .putBoolean("msg_${id}_photo", o.showPhoto)
                .putBoolean("msg_${id}_groups", o.showGroups)
                .putInt("msg_${id}_seconds", o.seconds)
                .putBoolean("msg_${id}_vibrate", o.vibrate)
                .putBoolean("msg_${id}_tap", o.tapOpens)
                .apply()
        }
    }
}
