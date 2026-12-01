# RAM IA pour macOS

Application desktop Java 17/Swing utilisant la même interface et le même client API que Windows, dans `shared/desktop-ui`.

## Fonctions présentes dans le code

- Inscription, vérification email, connexion et déconnexion.
- Assistant texte, historique des conversations et tâches.
- Mémoires : consultation, ajout, modification et suppression selon les droits du compte.
- Vision avec sélection d’image et consentement explicite.
- Web Agent distant avec confirmation des actions sensibles.
- Profil, abonnement, paramètres de connexion API.
- Rappels programmés côté serveur (Ultra/Agent), liste, pause, reprise et suppression.
- Boîte de notifications avec actualisation automatique lorsque la page est ouverte.
- Actions système limitées et allowlistées ; une ouverture transmise au système n’est pas présentée comme une action métier vérifiée.

## Limites connues

La capture micro et la lecture vocale ne sont pas encore intégrées au client desktop. Les actions natives restent limitées à l’adaptateur autorisé et ne sont pas équivalentes aux capacités Android. Les jetons desktop sont conservés en mémoire et disparaissent à la fermeture. Les parcours macOS, permissions et notifications doivent encore être vérifiés sur un appareil réel.

## Lancement et paquet

Depuis `apps/desktop`, avec Gradle et JDK 17+ :

```sh
../../gradlew :macos:run
../../gradlew :macos:installDist
```

Définir `RAMIA_API_BASE_URL=https://votre-api`. Les paquets APP/DMG distribuables doivent être créés sur macOS, signés et notariés.