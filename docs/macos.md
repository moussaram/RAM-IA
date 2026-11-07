# Client RAM IA macOS

## État

Audit local 2026-10-08 : `:macos:build` et les smoke checks Java partagés passent sous Termux. Cela valide la compilation du JAR, pas le lancement sous macOS ni la signature/notarisation. Aucun macOS n’est disponible pour vérifier les actions système et l’UI native.

Client Java 17/Swing partageant les écrans, contrats et client API avec Windows dans `shared/desktop-ui`. Il inclut inscription/vérification email, connexion et renouvellement mémoire, assistant texte, quota, historique détaillé, tâches, CRUD mémoire, profil, abonnement, vision avec consentement et Web Agent avec confirmation. Les applications connues sont lancées via Launch Services (`open -a`) après confirmation; réglages et URL sont limités à une liste autorisée. Les actions sont journalisées au backend.

La voix, la lecture globale de l’écran, l’automatisation persistante et les paiements effectifs ne sont pas encore livrés. Les permissions macOS micro/accessibilité ne sont donc pas demandées par ce client.

## Configuration et lancement

JDK 17+ et Gradle sont requis. Depuis la racine :

```sh
sh ./gradlew -p apps/desktop :macos:run
sh ./gradlew -p apps/desktop :macos:installDist
```

Définir `RAMIA_API_BASE_URL=https://api.example`. L’API doit être HTTPS. Les secrets fournisseur restent sur le backend; la session est effacée quand l’application se ferme.

## Application et DMG

Sur macOS avec JDK 17+ (`jpackage`) :

```sh
./gradlew -p apps/desktop :macos:packageAppImage
./gradlew -p apps/desktop :macos:packageDmg
```

Les artefacts arrivent sous `apps/macos/build/distributions/`. Signature Developer ID, notarisation Apple et validation sur machine propre restent nécessaires avant distribution. Le DMG doit être produit sur macOS.
