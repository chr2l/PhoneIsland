package com.maitre.island.live

import android.content.Context

/** Chaque activité de l'île s'active ou se désactive dans l'écran de l'appli. */
enum class LiveFeature(val key: String, val label: String, val description: String) {
    Calls("live_calls", "Appels", "Appel entrant avec Décrocher / Refuser, puis la durée de l'appel."),
    Timers("live_timers", "Minuteur et chrono", "Le compte à rebours ou le chrono de l'appli Horloge reste visible."),
    Alarms("live_alarms", "Alarmes", "L'alarme qui sonne, avec Répéter et Arrêter."),
    Charging("live_charging", "Charge", "Animation et pourcentage quand tu branches le téléphone."),
    Bluetooth("live_bluetooth", "Écouteurs Bluetooth", "Nom et batterie des écouteurs à la connexion."),
    Ringer("live_ringer", "Mode silencieux", "Petite animation quand tu passes en silencieux, vibreur ou sonnerie."),
    Navigation("live_navigation", "Navigation", "Maps, Waze, Roole, Coyote, Citymapper, Mappy… : prochaine direction, distance et heure d'arrivée."),
    Rides("live_rides", "Livraisons et VTC", "Uber, Uber Eats, Deliveroo, Bolt… : le temps d'arrivée en direct."),
    Workout("live_workout", "Sport et musculation", "Hevy, Strong, JEFIT, Strava, adidas Running… : séance en cours : exercice, durée et minuteur de repos, avec les boutons de l'appli."),
    Claude("live_ai_claude", "Claude", "Réponse en cours ou prête, mode vocal : l'île le montre et s'ouvre quand c'est prêt."),
    ChatGpt("live_ai_chatgpt", "ChatGPT", "Réponse en cours ou prête, mode vocal : l'île le montre et s'ouvre quand c'est prêt."),
    Gemini("live_ai_gemini", "Gemini", "Réponse en cours ou prête, Gemini Live : l'île le montre et s'ouvre quand c'est prêt."),
    OtherAi("live_ai_others", "Autres IA", "Copilot, Perplexity, Le Chat (Mistral), DeepSeek, Grok, Meta AI : réponse en cours ou prête."),
    Groceries("live_groceries", "Drives de courses", "Leclerc, Carrefour, Auchan, Intermarché, Courses U, Lidl, Monoprix… : statut de la commande et créneau de retrait."),
    FoodOrders("live_food_orders", "Commandes à emporter", "Burger King, McDonald's, KFC, Starbucks, Too Good To Go… : commande en préparation ou prête."),
    Payments("live_payments", "Paiements et épargne", "PayPal, Bitstack, Blip, Lydia, Revolut, Coinbase… : argent reçu ou envoyé, achat de bitcoin : le montant s'affiche quelques minutes."),
    Immich("live_immich", "Sauvegarde photos", "Immich, Google Photos, Nextcloud, Ente… : progression de la sauvegarde des photos."),
    QuickReplies("live_quick_replies", "Actions rapides des messages", "Gmail, Instagram, Messenger, WhatsApp… : réponses en un geste, J'aime, Archiver, Marquer comme lu."),
    Downloads("live_downloads", "Téléchargements", "La progression d'un téléchargement ou d'une installation."),
    ;

    fun isOn(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE).getBoolean(key, true)

    fun set(c: Context, on: Boolean) =
        c.getSharedPreferences("island", Context.MODE_PRIVATE).edit().putBoolean(key, on).apply()
}
