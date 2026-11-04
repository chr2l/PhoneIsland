# Consignes pour Claude — Island (PhoneIsland)

- Français simple, phrases courtes : l'utilisateur ne code pas. Détail et architecture : README.md (section Architecture).
- Appli Android en Kotlin pour Nothing Phone (3a) Pro : code dans `app/src/main/java/com/maitre/island/` (`Prefs.kt`, `media/`, overlay du service d'accessibilité).
- Vérifier : `./gradlew assembleDebug`. Si Gradle/SDK manque dans la session, pousser : le workflow `build.yml` construit l'APK (onglet Actions).
- Pas de clé API obligatoire : la capture part dans l'appli Claude. Ne jamais committer de clé API ni de keystore.
- Branches `claude/*` : PR fusionnée automatiquement dans `main`.
- Modifications ciblées (Edit) ; ouvrir seulement les fichiers concernés.

- rtk actif (hook) : sortie Bash compressée auto. Sortie brute : `rtk bypass <cmd>`. Read/Grep/Glob non concernés.
