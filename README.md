# Island — Dynamic Island pour Nothing Phone (3a) Pro

Une pilule noire qui entoure la caméra frontale et s'ouvre en panneau, comme sur iPhone.

## Ce que fait la v0.1

| Fonction | Comment |
|---|---|
| **Pilule autour de la caméra** | Overlay d'un service d'accessibilité (`TYPE_ACCESSIBILITY_OVERLAY`). Se place **toute seule** sur la caméra grâce à l'encoche déclarée par le téléphone (`DisplayCutout`, tous modèles), sinon au milieu de la barre d'état. Retouche : appui long + glisser sur la pilule, ou curseurs gauche/droite, haut/bas, taille (bouton pour revenir à l'automatique). |
| **Média** | Pochette + égaliseur animé dans la pilule. Touche : panneau avec titre, artiste, barre de progression (déplaçable), précédent / lecture-pause / suivant. Touche la pochette pour ouvrir l'appli (Spotify, YouTube, Deezer…). |
| **Aperçu des messages** | Un message arrive (SMS, WhatsApp, Messenger, Gmail, Instagram, Telegram, Signal…) : l'île s'élargit 6 s avec la photo du contact, l'icône de l'appli, l'expéditeur et le début du texte. Touche pour ouvrir la conversation. Chaque appli s'active ou se désactive dans l'écran de l'appli (section 5). Texte masqué si le téléphone est verrouillé (réglable). Respecte « Ne pas déranger ». |
| **Activités en direct** | Appel entrant (Décrocher / Refuser) puis durée de l'appel, minuteur et chrono de l'Horloge, alarme qui sonne (Répéter / Arrêter), navigation Maps / Waze (direction + distance), Uber / Deliveroo / Bolt (temps d'arrivée), téléchargements (progression). Lu depuis les notifications. Petites animations : charge (batterie + %), écouteurs Bluetooth (nom + batterie), mode silencieux / vibreur. Un interrupteur par activité (section 6). |


## Installer

1. Ouvre le dossier dans **Android Studio** (Ladybug ou plus récent) et lance sur le téléphone, *ou* pousse sur GitHub : le workflow `Build APK` produit l'APK à télécharger dans l'onglet Actions.
2. Dans l'appli Island :
   - active le **service d'accessibilité** ;
   - autorise l'**accès aux notifications** ;
   - si Android affiche « Paramètre restreint » : Infos de l'appli → ⋮ → *Autoriser les paramètres restreints*, puis recommence ;
   - si la pilule est un peu décalée : appui long dessus puis glisser, ou curseurs dans l'appli.
3. **Mises à jour** : bouton « Mettre à jour » en haut de l'appli (la première fois, autorise Island à installer des applis).
4. Nothing OS peut tuer les services en arrière-plan : Paramètres → Batterie → Island → *Aucune restriction*.

## Architecture

```
app/src/main/java/com/maitre/island/
├── Prefs.kt                     réglages (retouche de position, messages)
├── live/
│   ├── LiveActivity.kt          activités en cours + alertes passagères (LiveRepository)
│   ├── LiveReader.kt            notification → appel, minuteur, alarme, Maps, VTC, téléchargement
│   ├── SystemEvents.kt          charge, écouteurs Bluetooth, mode sonnerie
│   └── LiveFeature.kt           interrupteurs de chaque activité
├── messages/
│   ├── MessageSources.kt        liste des messageries connues (paquets Android)
│   ├── MessageReader.kt         notification → message (expéditeur, texte, icônes)
│   └── MessageRepository.kt     dernier message affiché dans l'île
├── media/
│   ├── MediaListenerService.kt  NotificationListener → sessions média actives
│   └── MediaRepository.kt       état du média + commandes (play, next, seek)
├── overlay/
│   ├── IslandService.kt         service d'accessibilité : overlay, placement, glisser
│   ├── CameraSpot.kt            position de la caméra (DisplayCutout)
│   └── OverlayLifecycleOwner.kt pour faire tourner Compose hors d'une Activity
└── ui/
    ├── IslandUi.kt              pilule + panneaux Média / Message
    ├── LiveUi.kt                pilule et panneaux des activités en direct + alertes
    ├── LiveSettings.kt          section « Activités en direct » de l'écran de configuration
    └── MainActivity.kt          écran de configuration
```

## Idées pour la suite

**Île « vivante » (ce qui s'affiche tout seul)**
- **Code de vérification (OTP)** : détecté dans un SMS, copié en un tap.

**Spécifique Nothing**
- **Glyph** : faire réagir la LED Glyph au rythme de la musique (SDK Glyph Developer Kit de Nothing).
- Style **Nothing** : police à points (NDot) et rouge Nothing pour les accents.

**Confort**
- Glisser gauche/droite sur la pilule pour piste précédente/suivante.
- Masquer l'île en plein écran (vidéo, jeux).
- Couleur de l'égaliseur tirée de la pochette.
