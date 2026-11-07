# RAM IA pour macOS

Application desktop native Java 17/Swing utilisant le même code d’interface et le même client API que Windows (`shared/desktop-ui`). Elle propose connexion/inscription/vérification email, assistant texte, historique, tâches, mémoire (selon droits serveur), abonnement et Web Agent distant avec confirmation interactive des actions à risque.

Le client appelle le backend commun en HTTPS; les jetons restent en mémoire et disparaissent à la fermeture. Aucun secret OpenAI/SasPay n’est inclus.

Depuis `apps/desktop`, avec Gradle et JDK 17+ :

```sh
../../gradlew :macos:run
../../gradlew :macos:installDist
```

Définir `RAMIA_API_BASE_URL=https://votre-api`. Une application APP/DMG distribuable, signée et notariée, doit être créée sur un hôte macOS avec `jpackage` et certificats Apple. L’audio, les actions système locales, les automatisations et l’édition de profil restent à implémenter.
