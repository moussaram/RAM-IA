# Client RAM IA Windows

## État

Audit local 2026-10-08 : `:windows:build` et les smoke checks Java partagés passent sous Termux. Cela valide la compilation du JAR, pas le lancement sous Windows ni la signature/installateur. Aucun environnement Windows n’est disponible pour vérifier les actions système et l’UI native.

Client Java 17/Swing partagé avec macOS dans `shared/desktop-ui`. Le client inclut l’inscription et la vérification email, connexion/renouvellement de session en mémoire, chat `/agent/turn`, quota, historique avec détail, tâches, CRUD mémoire, profil, état d’abonnement, sélection d’image avec consentement et Web Agent avec confirmations serveur. Il exécute par confirmation explicite les capacités de la liste autorisée : ouverture d’applications connues ou de leur site, URL HTTPS, réglages Windows autorisés, brouillons WhatsApp/réseaux sociaux et préparation du gestionnaire `tel:`. Il consigne chaque action confirmée dans l’historique serveur.

La voix, la lecture globale d’écran, les automatismes desktop persistants et les paiements effectifs restent indisponibles. Le parcours SasPay dépend du backend, dont les routes peuvent retourner 501/503. Le client affiche les droits venant du serveur; aucun plan n’est activé côté UI.

## Configuration et lancement

JDK 17+ et Gradle (le wrapper du dépôt convient) sont requis. Depuis la racine :

```sh
sh ./gradlew -p apps/desktop :windows:run
sh ./gradlew -p apps/desktop :windows:installDist
```

Configurer `RAMIA_API_BASE_URL=https://api.example` dans l’environnement. L’application exige HTTPS. Elle ne contient aucun secret OpenAI/SasPay et efface ses jetons à la fermeture.

## Installateur

Sur un hôte Windows doté de JDK 17+ (`jpackage`) et de WiX :

```powershell
.\gradlew.bat -p apps/desktop :windows:packageMsi
.\gradlew.bat -p apps/desktop :windows:packageExe
```

Les artefacts apparaissent sous `apps/windows/build/distributions/`. Signature Authenticode et validation d’installation restent requises avant distribution. La compilation d’un installateur Windows doit être faite sur Windows.
