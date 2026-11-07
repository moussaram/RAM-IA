# RAM IA pour Windows

Application desktop native Java 17/Swing, avec code d’interface et client API partagés avec macOS dans `shared/desktop-ui`. Elle propose connexion/inscription/vérification email, assistant texte, historique, tâches, mémoire (selon droits serveur), abonnement et Web Agent distant avec confirmation interactive des actions à risque.

Le client appelle le backend commun en HTTPS (`/auth/*`, `/agent/turn`, `/conversations`, `/agent/tasks`, `/memories`, `/subscription`, `/agent/browser/*`). Les jetons restent en mémoire et disparaissent à la fermeture. Aucun secret OpenAI/SasPay n’est inclus.

Depuis `apps/desktop`, avec Gradle et JDK 17+ :

```sh
../../gradlew :windows:run
../../gradlew :windows:installDist
```

Définir `RAMIA_API_BASE_URL=https://votre-api` avant le lancement. Un MSI/EXE distribuable signé exige un hôte Windows et `jpackage` avec certificat de signature. L’audio, les actions système locales, les automatisations et l’édition de profil restent à implémenter; elles ne sont pas simulées.
