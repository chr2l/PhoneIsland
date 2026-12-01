package com.maitre.island.messages

/** Une appli de messagerie dont l'île peut afficher les messages. */
data class MessageSource(val id: String, val label: String, val packages: List<String>)

/**
 * Applis connues. Les noms de paquets doivent aussi figurer dans <queries> du manifeste,
 * sinon Android 11+ cache leur icône et leur nom.
 */
object MessageSources {
    val known = listOf(
        MessageSource("sms", "Messages (SMS)", listOf("com.google.android.apps.messaging", "com.nothing.messaging")),
        MessageSource("whatsapp", "WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
        MessageSource("messenger", "Messenger", listOf("com.facebook.orca", "com.facebook.mlite")),
        MessageSource("facebook", "Facebook", listOf("com.facebook.katana", "com.facebook.lite")),
        MessageSource("gmail", "Gmail", listOf("com.google.android.gm", "com.google.android.gm.lite")),
        MessageSource("instagram", "Instagram", listOf("com.instagram.android", "com.instagram.lite", "com.instagram.barcelona")),
        MessageSource("telegram", "Telegram", listOf("org.telegram.messenger", "org.telegram.plus")),
        MessageSource("signal", "Signal", listOf("org.thoughtcrime.securesms")),
        MessageSource("snapchat", "Snapchat", listOf("com.snapchat.android")),
        MessageSource("discord", "Discord", listOf("com.discord")),
        MessageSource("outlook", "Outlook", listOf("com.microsoft.office.outlook")),
        MessageSource("teams", "Teams", listOf("com.microsoft.teams")),
        MessageSource("slack", "Slack", listOf("com.Slack")),
    )

    /** Toute autre appli qui publie une notification de type « message ». */
    val others = MessageSource("others", "Autres applis de messagerie", emptyList())

    fun forPackage(pkg: String): MessageSource? = known.firstOrNull { pkg in it.packages }
}
