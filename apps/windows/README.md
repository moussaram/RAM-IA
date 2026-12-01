# RAM IA pour Windows

Application desktop Java 17/Swing utilisant l’interface et le client API partagés dans `shared/desktop-ui`.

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

La dictée vocale utilise Java Sound et l’API de transcription après confirmation explicite ; la lecture vocale locale utilise Windows System.Speech. La présence d’une voix française et les autorisations micro dépendent de la configuration Windows. Les actions natives restent limitées à l’adaptateur autorisé. Les jetons desktop sont conservés en mémoire. Un essai réel sur Windows reste obligatoire.

## Lancement et paquet

Depuis `apps/desktop`, avec Gradle et JDK 17+ :

```sh
../../gradlew :windows:run
../../gradlew :windows:installDist
```

Définir `RAMIA_API_BASE_URL=https://votre-api`. Les tâches MSI/EXE exigent un hôte Windows et une signature avant distribution.