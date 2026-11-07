# Android

État d’audit (2026-10-08) : le build APK a été tenté dans Termux ARM64 et bloque à `processDebugResources`, car AAPT2 téléchargé est un binaire Linux x86. L’APK debug trouvé dans `build/` est un artefact antérieur et n’est pas une preuve que la source actuelle compile. Aucun appareil Android n’est connecté; `adb` local ne démarre pas à cause d’une incompatibilité de bibliothèque native.

L’application Android de référence reste dans `apps/android/` et le module `:app` continue de pointer vers ce chemin dans `settings.gradle.kts`. Les actions propres à Android restent dans `apps/android/platform/executor/`. Cette migration n’a déplacé ni réécrit les sources Android.

L’application utilise Kotlin, Jetpack Compose, Room, WorkManager, Android intents, Android Keystore et le backend HTTPS commun. Les écrans et capacités détaillés sont inventoriés dans [`feature-parity.md`](feature-parity.md).

## Build

Ouvrir le projet racine dans Android Studio avec JDK 17+ et SDK Android configuré, ou lancer :

```sh
./gradlew -PramiaApiBaseUrl=https://votre-api.example :app:assembleDebug
```

L’URL par défaut est `.invalid` pour empêcher un envoi vers un serveur non configuré. La clé OpenAI et les secrets de paiement restent côté serveur.

Les changements récents ajoutent seulement des fichiers desktop/Web et de la documentation; aucun module Android n’a été changé. La compilation Android doit être validée dans un environnement Android compatible avant release. Le build APK/AAB signé et les tests sur appareil ne sont pas déclarés réussis par cette phase.
