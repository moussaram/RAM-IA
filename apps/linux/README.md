# RAM IA pour Linux

Client desktop RAM IA pour Linux, construit avec Java 17/Swing et le même moteur d’interface/API que Windows et macOS. Il conserve l’expérience RAM IA/Jarvis et se connecte au backend commun en HTTPS.

## Fonctions du premier incrément

- Inscription, vérification email, connexion et session en mémoire.
- Assistant texte, historique, tâches, mémoires, vision avec consentement, abonnement et Web Agent avec confirmations.
- Ouverture d’URL HTTPS via xdg-open.
- Ouverture des panneaux de configuration GNOME/KDE reconnus, après confirmation.
- Notifications via notify-send quand le service de notifications est disponible.
- Informations système non sensibles.

Les applications de messagerie et réseaux sociaux utilisent leur version Web de secours. RAM IA n’exécute pas de commandes shell arbitraires, ne lit pas les fichiers sans sélection de l’utilisateur et ne modifie pas silencieusement les réglages. Les actions proposées restent soumises à confirmation explicite.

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

DEB nécessite dpkg-deb/fakeroot et RPM nécessite rpmbuild. Les paquets doivent être produits et testés sur une machine Linux cible. La voix native, le barge-in, la lecture globale d’écran et les automatisations natives restent à réaliser.
