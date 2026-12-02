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
    BatteryLow("live_battery_low", "Batterie faible", "Alerte à 20 % puis à 10 % quand le téléphone n'est pas en charge."),
    Network("live_network", "Wi-Fi, VPN et partage de connexion", "Petite animation quand le Wi-Fi se connecte ou se coupe, quand un VPN s'active ou quand le partage de connexion s'allume."),
    Flashlight("live_flashlight", "Lampe torche", "Petite animation quand tu allumes ou éteins la lampe torche."),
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

    private fun sp(c: Context) = c.getSharedPreferences("island", Context.MODE_PRIVATE)

    fun isOn(c: Context) = sp(c).getBoolean(key, true)

    fun set(c: Context, on: Boolean) = sp(c).edit().putBoolean(key, on).apply()

    // ---------- Options de l'écran de détail ----------

    /** Animation passagère (quelques secondes) plutôt qu'activité qui reste dans la pilule. */
    val isAlert: Boolean get() = this in setOf(Charging, Bluetooth, Ringer, BatteryLow, Network, Flashlight)

    /** Activité qui peut « sonner » et ouvrir l'île toute seule. */
    val canRing: Boolean get() = this == Calls || this == Alarms

    /** Activité qui ouvre l'île quelques secondes quand c'est prêt (réponse d'IA, commande, paiement). */
    val canPop: Boolean get() = this in setOf(Claude, ChatGpt, Gemini, OtherAi, Groceries, FoodOrders, Payments)

    /** A un écran d'options (les actions rapides des messages se règlent avec les messageries). */
    val hasOptions: Boolean get() = this != QuickReplies

    /** Appel ou alarme qui sonne : ouvrir l'île en grand automatiquement. */
    fun autoOpen(c: Context) = sp(c).getBoolean("${key}_autoopen", true)
    fun setAutoOpen(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_autoopen", on).apply()

    /** Toucher la pilule ouvre directement l'appli (Maps, Uber…) au lieu du panneau de détail. */
    fun tapOpensApp(c: Context) = sp(c).getBoolean("${key}_tapapp", false)
    fun setTapOpensApp(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_tapapp", on).apply()

    /** Durée d'affichage d'une animation passagère, en millisecondes. */
    fun alertMs(c: Context) = sp(c).getInt("${key}_ms", 3500)
    fun setAlertMs(c: Context, ms: Int) = sp(c).edit().putInt("${key}_ms", ms).apply()

    /** Montrer la photo (contact pour un appel, flèche ou chauffeur pour Maps / Uber). */
    fun showImage(c: Context) = sp(c).getBoolean("${key}_image", true)
    fun setShowImage(c: Context, on: Boolean) = sp(c).edit().putBoolean("${key}_image", on).apply()

    /** Charge : n'afficher l'animation qu'en dessous de ce pourcentage (100 = toujours). */
    fun chargeBelow(c: Context) = sp(c).getInt("${key}_below", 100)
    fun setChargeBelow(c: Context, pct: Int) = sp(c).edit().putInt("${key}_below", pct).apply()

    companion object {
        /** Durées proposées pour les animations passagères. */
        val ALERT_DURATIONS = listOf(2000, 3500, 6000)

        /** Pour une activité précise, préférer LiveReader.featureOf (IA et commandes dépendent de l'appli). */
        fun of(kind: LiveKind): LiveFeature = when (kind) {
            LiveKind.Call -> Calls
            LiveKind.Alarm -> Alarms
            LiveKind.Navigation -> Navigation
            LiveKind.Timer, LiveKind.Stopwatch -> Timers
            LiveKind.Workout -> Workout
            LiveKind.Ride -> Rides
            LiveKind.Grocery -> Groceries
            LiveKind.Payment -> Payments
            LiveKind.Assistant -> OtherAi
            LiveKind.Backup -> Immich
            LiveKind.Download -> Downloads
        }

        fun of(kind: AlertKind): LiveFeature = when (kind) {
            AlertKind.Charging -> Charging
            AlertKind.Bluetooth -> Bluetooth
            AlertKind.Ringer -> Ringer
            AlertKind.BatteryLow -> BatteryLow
            AlertKind.Wifi, AlertKind.Vpn, AlertKind.Hotspot -> Network
            AlertKind.Flashlight -> Flashlight
        }
    }
}
