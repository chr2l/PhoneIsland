# Island — Dynamic Island pour Nothing Phone (3a) Pro

Une pilule noire qui entoure la caméra frontale et s'ouvre en panneau, comme sur iPhone.

## Fonctions

| Fonction | Comment |
|---|---|
| **Pilule autour de la caméra** | Overlay d'un service d'accessibilité (`TYPE_ACCESSIBILITY_OVERLAY`). Se place **toute seule** sur la caméra grâce à l'encoche déclarée par le téléphone (`DisplayCutout`, tous modèles), sinon au milieu de la barre d'état. Retouche (dans l'appli seulement) : curseurs gauche/droite, haut/bas, taille (bouton pour revenir à l'automatique). |
| **Média** | Pochette + égaliseur animé dans la pilule. Touche : panneau avec titre, artiste, barre de progression (déplaçable), précédent / lecture-pause / suivant. Touche la pochette pour ouvrir l'appli (Spotify, YouTube, Deezer…). |
| **Aperçu des messages** | Un message arrive (SMS, WhatsApp, Messenger, Gmail, Instagram, Telegram, Signal…) : l'île s'élargit 6 s avec la photo du contact, l'icône de l'appli, l'expéditeur et le début du texte. Touche pour ouvrir la conversation. Chaque appli s'active ou se désactive dans l'écran de l'appli (section 5). Texte masqué si le téléphone est verrouillé (réglable). Respecte « Ne pas déranger ». |
| **Activités en direct** | Appel entrant (Décrocher / Refuser) puis durée de l'appel, minuteur et chrono de l'Horloge, alarme qui sonne (Répéter / Arrêter), navigation Maps / Waze (direction + distance), Uber / Deliveroo / Bolt (temps d'arrivée), téléchargements (progression), séance de muscu Hevy / Strong… (exercice, durée, repos), Claude / ChatGPT / Gemini (réponse en cours ou prête), drives Leclerc / Carrefour / Auchan… (statut, créneau de retrait), commandes Burger King / McDo…, paiements PayPal / Bitstack / Blip…, sauvegarde photos Immich / Google Photos…, Roole / Coyote en navigation. Actions rapides sous les messages (Gmail, Instagram, Messenger, WhatsApp…) : réponses en un geste, J'aime, Archiver, Marquer comme lu. Lu depuis les notifications. Petites animations : charge (batterie + %), écouteurs Bluetooth (nom + batterie), mode silencieux / vibreur. Un interrupteur par activité (section 6). |


## Installer

1. Télécharge le dernier APK : **[island.apk](https://github.com/chr2l/PhoneIsland/releases/download/latest/island.apk)** (page [Releases](https://github.com/chr2l/PhoneIsland/releases/tag/latest)). Android demandera d'autoriser l'installation depuis ton navigateur.
2. Au premier lancement, un **guide pas à pas** explique chaque autorisation et ouvre le bon réglage (on peut le revoir dans Réglages → « Revoir le guide »). En résumé :
   - active le **service d'accessibilité** ;
   - autorise l'**accès aux notifications** ;
   - si Android affiche « Paramètre restreint » : Infos de l'appli → ⋮ → *Autoriser les paramètres restreints*, puis recommence ;
   - si la pilule est un peu décalée : curseurs dans l'appli (onglet « L'île »).
3. **Mises à jour** : bouton « Mettre à jour » en haut de l'appli (la première fois, autorise Island à installer des applis).
4. Nothing OS peut tuer les services en arrière-plan : Paramètres → Batterie → Island → *Aucune restriction*.

**Vie privée** : le service d'accessibilité sert seulement à dessiner l'île par-dessus les autres applis, et l'accès aux notifications à afficher médias, messages et activités dans l'île. Tout reste sur le téléphone. Rien n'est envoyé sur Internet, sauf le téléchargement des mises à jour depuis ce dépôt.

## Compiler soi-même

Android Studio (Ladybug ou plus récent), JDK 17, puis `./gradlew assembleDebug`. Chaque push sur GitHub construit aussi l'APK (workflow `Build APK`) et le publie dans la release `latest`. L'APK release est signé avec une clé fournie par les secrets GitHub `KEYSTORE_BASE64` et `KEYSTORE_PASSWORD` ; sans eux, le workflow produit un APK debug.

## Architecture

```
app/src/main/java/com/maitre/island/
├── Prefs.kt                     réglages (retouche de position, messages)
├── SettingsBackup.kt            sauvegarder / restaurer les réglages dans un fichier
├── IslandApp.kt                 démarrage de l'appli (branche le journal des plantages)
├── crash/CrashLog.kt            journal local des plantages et arrêts par Android (Réglages → Plantages)
├── history/NotificationHistory.kt  historique local des notifications (300 dernières)
├── update/Updater.kt            bouton « Mettre à jour » (télécharge la dernière release)
├── live/
│   ├── LiveActivity.kt          activités en cours + alertes passagères (LiveRepository)
│   ├── LiveReader.kt            notification → appel, minuteur, alarme, Maps, VTC, téléchargement
│   ├── WorkoutParser.kt         séance de sport (Hevy, Strong…) : lit aussi les vues perso → repos, série, reps × poids, Valider
│   ├── WorkoutPrefs.kt          réglages Sport (gauche de la pilule, fin du repos)
│   ├── SystemEvents.kt          charge, écouteurs, sonnerie, batterie faible, Wi-Fi/VPN, partage, lampe, fin d'appel
│   ├── CallAudio.kt             boutons Muet / Haut-parleur pendant un appel
│   └── LiveFeature.kt           interrupteurs de chaque activité
├── messages/
│   ├── MessageSources.kt        liste des messageries connues (paquets Android)
│   ├── MessageReader.kt         notification → message (expéditeur, texte, icônes)
│   ├── Otp.kt                   repère un code de vérification dans un message
│   └── MessageRepository.kt     dernier message affiché dans l'île
├── media/
│   ├── MediaListenerService.kt  NotificationListener → sessions média actives
│   └── MediaRepository.kt       état du média + commandes (play, next, seek)
├── overlay/
│   ├── IslandService.kt         service d'accessibilité : overlay, placement, glisser
│   ├── CameraSpot.kt            position de la caméra (DisplayCutout)
│   ├── HeadsUpHider.kt          range la bannière système en double (geste vers le haut)
│   └── OverlayLifecycleOwner.kt pour faire tourner Compose hors d'une Activity
└── ui/
    ├── IslandUi.kt              pilule + panneaux Média / Message
    ├── LiveUi.kt                pilule et panneaux des activités en direct + alertes
    ├── LiveSettings.kt          section « Activités en direct » de l'écran de configuration
    ├── Onboarding.kt            guide du premier lancement (autorisations une par une)
    └── MainActivity.kt          écran de configuration
```

## Idées pour la suite

**Île « vivante » (ce qui s'affiche tout seul)**

**Spécifique Nothing**
- **Glyph** : faire réagir la LED Glyph au rythme de la musique (SDK Glyph Developer Kit de Nothing).
- Style **Nothing** : police à points (NDot) et rouge Nothing pour les accents.

**Confort**
- Glisser gauche/droite sur la pilule pour piste précédente/suivante.
- Couleur de l'égaliseur tirée de la pochette.

## Licence

AGPL v3 : tu peux utiliser, modifier et partager ce code, à condition que toute version modifiée publiée reste sous AGPL v3 avec son code source. Cela vaut aussi si une version modifiée est proposée à d'autres via un réseau (serveur, service en ligne) : son code source doit alors leur être fourni. Texte complet dans [LICENSE](LICENSE).
