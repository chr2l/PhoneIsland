package com.maitre.island.clauwn

sealed interface ClauWnState {
    data object Idle : ClauWnState
    data class Loading(val label: String) : ClauWnState
    data class Answer(val text: String) : ClauWnState
    data class Error(val message: String) : ClauWnState
}

/** Raccourcis proposés sous la bulle ClauWn. */
val QUICK_PROMPTS = listOf(
    "Explique" to "Explique-moi ce qu'il y a à l'écran.",
    "Résume" to "Résume ce contenu en 3 points.",
    "Traduis" to "Traduis le texte visible en français.",
    "Réponds" to "Propose une réponse à ce message, prête à envoyer.",
    "Infos clés" to "Extrais les infos utiles (dates, adresses, montants, numéros, liens).",
)
