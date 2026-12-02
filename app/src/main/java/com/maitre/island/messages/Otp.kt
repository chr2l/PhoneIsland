package com.maitre.island.messages

/**
 * Repère un code de vérification (« Votre code : 482913 », « G-123456 est votre code Google »…)
 * dans le texte d'un message. Il faut un mot qui parle de code, pour ne pas prendre un numéro
 * de téléphone ou un montant.
 */
object Otp {
    private val KEYWORDS = Regex(
        "code|otp|mot de passe|password|passcode|v[ée]rification|verification|confirm|authentifi|connexion|login|sign.?in|pin\\b|s[ée]curit",
        RegexOption.IGNORE_CASE,
    )

    /** 4 à 8 chiffres (éventuellement « 123 456 » ou « 123-456 »), précédés ou non d'une lettre et d'un tiret (G-123456). */
    private val CODE = Regex("""(?<![\d.,:/€$£])(?:[A-Z]-)?(\d{3}[ -]\d{3}|\d{4,8})(?![\d.,:/€$£%]|\s?(?:€|eur|h\b|min))""", RegexOption.IGNORE_CASE)

    fun find(text: String): String? {
        if (!KEYWORDS.containsMatchIn(text)) return null
        return CODE.findAll(text)
            .map { it.groupValues[1].replace(" ", "").replace("-", "") }
            // Une année (2025, 2026…) n'est presque jamais un code.
            .firstOrNull { !(it.length == 4 && it.toInt() in 1990..2099) }
    }
}
