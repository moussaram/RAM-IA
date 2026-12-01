# RAM IA pour Linux

Client desktop RAM IA Java 17/Swing utilisant le même moteur d’interface et le même client API que Windows et macOS.

## Fonctions présentes dans le code

- Inscription, vérification email, connexion et déconnexion.
- Assistant texte, historique, tâches, mémoires, vision avec consentement, profil et abonnement.
- Web Agent distant avec confirmations des actions à risque.
- Rappels planifiés côté serveur (Ultra/Agent), gestion des rappels et boîte de notifications actualisée lorsque sa page est ouverte.
- Ouverture d’URL HTTPS via xdg-open.
- Ouverture des panneaux GNOME/KDE explicitement allowlistés.
- Notifications locales via notify-send lorsque le service est disponible.
- Applications de messagerie et réseaux sociaux via leur version Web de secours.

## Limites connues

La dictée vocale utilise Java Sound et l’API de transcription après confirmation explicite ; la lecture vocale locale nécessite espeak-ng, espeak ou speech-dispatcher. Les actions système restent allowlistées : RAM IA n’exécute pas de commandes shell arbitraires et ne prétend pas vérifier une action après avoir remis la main au système. Les parcours Linux doivent encore être vérifiés sur des distributions réelles et sous X11/Wayland.

## Prérequis et lancement

Linux graphique X11 ou Wayland, JDK 17+, Gradle et un navigateur par défaut. xdg-utils, notify-send, GNOME Control Center et KDE System Settings sont facultatifs.

```bash
RAMIA_API_BASE_URL=https://votre-api.example sh ./gradlew -p apps/desktop :linux:run
sh ./gradlew -p apps/desktop :linux:installDist
```

## Paquets

Sur Linux avec JDK 17+ et jpackage :

```bash
sh ./gradlew -p apps/desktop :linux:packageAppImage
sh ./gradlew -p apps/desktop :linux:packageDeb
sh ./gradlew -p apps/desktop :linux:packageRpm
```

Le paquet nommé AppImage est actuellement un répertoire jpackage de type app-image ; l’archive de distribution est un TAR.GZ de ce répertoire, pas un fichier AppImage autonome.