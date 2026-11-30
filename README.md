# Island — Dynamic Island pour Nothing Phone (3a) Pro

Une pilule noire qui entoure la caméra frontale et s'ouvre en panneau, comme sur iPhone.

## Ce que fait la v0.1

| Fonction | Comment |
|---|---|
| **Pilule autour de la caméra** | Overlay d'un service d'accessibilité (`TYPE_ACCESSIBILITY_OVERLAY`), centré en haut, autorisé dans la zone de l'encoche. Position réglable au dp près. |
| **Média** | Pochette + égaliseur animé dans la pilule. Touche : panneau avec titre, artiste, barre de progression (déplaçable), précédent / lecture-pause / suivant. Touche la pochette pour ouvrir l'appli (Spotify, YouTube, Deezer…). |
| **Aperçu des messages** | Un message arrive (SMS, WhatsApp, Messenger, Gmail, Instagram, Telegram, Signal…) : l'île s'élargit 6 s avec la photo du contact, l'icône de l'appli, l'expéditeur et le début du texte. Touche pour ouvrir la conversation. Chaque appli s'active ou se désactive dans l'écran de l'appli (section 5). Texte masqué si le téléphone est verrouillé (réglable). Respecte « Ne pas déranger ». |
| **ClauWn** | Appui long sur l'île (ou bouton ✨). Choisis une consigne (Explique, Résume, Traduis, Réponds, Infos clés ou texte libre), puis **Écran** (capture entière) ou **Sélection** (tu entoures une zone au doigt). La capture part dans **l'appli Claude** avec ta consigne : ton abonnement habituel suffit, aucune clé API. La consigne est aussi copiée, au cas où il faudrait la coller. *Option* : avec une clé API, la réponse s'affiche directement dans l'île. |

La capture passe par `AccessibilityService.takeScreenshot()` : pas de popup « Commencer l'enregistrement ? » à chaque fois, et rien n'est capturé tant que tu n'appuies pas.

## Installer

1. Ouvre le dossier dans **Android Studio** (Ladybug ou plus récent) et lance sur le téléphone, *ou* pousse sur GitHub : le workflow `Build APK` produit l'APK à télécharger dans l'onglet Actions.
2. Dans l'appli Island :
   - active le **service d'accessibilité** ;
   - autorise l'**accès aux notifications** ;
   - si Android affiche « Paramètre restreint » : Infos de l'appli → ⋮ → *Autoriser les paramètres restreints*, puis recommence ;
   - installe l'**appli Claude** si ce n'est pas fait (clé API facultative) ;
   - règle la **position** pour que la pilule entoure la caméra.
3. Nothing OS peut tuer les services en arrière-plan : Paramètres → Batterie → Island → *Aucune restriction*.

## Architecture

```
app/src/main/java/com/maitre/island/
├── Prefs.kt                     réglages (clé API, modèle, position)
├── messages/
│   ├── MessageSources.kt        liste des messageries connues (paquets Android)
│   ├── MessageReader.kt         notification → message (expéditeur, texte, icônes)
│   └── MessageRepository.kt     dernier message affiché dans l'île
├── media/
│   ├── MediaListenerService.kt  NotificationListener → sessions média actives
│   └── MediaRepository.kt       état du média + commandes (play, next, seek)
├── clauwn/
│   ├── ClaudeAppShare.kt        envoi de la capture à l'appli Claude (sans clé API)
│   ├── ClaudeClient.kt          option : appel API direct, réponse dans l'île
│   └── ClauWnState.kt           états + raccourcis de consignes
├── overlay/
│   ├── IslandService.kt         service d'accessibilité : overlay, capture, texte écran
│   └── OverlayLifecycleOwner.kt pour faire tourner Compose hors d'une Activity
└── ui/
    ├── IslandUi.kt              pilule + panneaux Média / ClauWn
    ├── SelectionScreen.kt       sélection d'une zone au doigt
    └── MainActivity.kt          écran de configuration
```

## Idées pour la suite

**Île « vivante » (ce qui s'affiche tout seul)**
- **Minuteur / chrono** dans la pilule, avec compte à rebours.
- **Appel en cours** : durée, raccrocher, muet.
- **Charge** : animation + pourcentage + temps restant quand tu branches.
- **Navigation Maps** : prochaine direction et distance (lue depuis la notification).
- **Livraisons / VTC** : arrivée du Uber ou du livreur.
- **Code de vérification (OTP)** : détecté dans un SMS, copié en un tap.

**ClauWn, en plus**
- **Conversation** : poser une question de suite sur la même capture.
- **Actions** : créer l'événement d'agenda, le rappel, l'itinéraire ou le contact détecté.
- **Lecture du presse-papiers** : « traduis / reformule ce que je viens de copier ».
- **Dictée vocale** : appui long → tu parles → ClauWn répond.
- **Historique** des captures et réponses.

**Spécifique Nothing**
- **Glyph** : faire réagir la LED Glyph au rythme de la musique ou pendant que ClauWn réfléchit (SDK Glyph Developer Kit de Nothing).
- Style **Nothing** : police à points (NDot) et rouge Nothing pour les accents.

**Confort**
- Glisser gauche/droite sur la pilule pour piste précédente/suivante.
- Masquer l'île en plein écran (vidéo, jeux).
- Couleur de l'égaliseur tirée de la pochette.
- Clé API chiffrée (Android Keystore).
