# RAM IA

Assistant multiplateforme construit autour du client Android de référence et d’un backend commun.

## Clients

- apps/android/ : Kotlin + Jetpack Compose, actions natives Android.
- apps/windows/ : client desktop Java 17; voir docs/windows.md.
- apps/macos/ : client desktop Java 17; voir docs/macos.md.
- apps/linux/ : client desktop Java 17; voir docs/linux.md.
- website/assistant/ : client Web authentifié et relié au backend commun.
- shared/desktop-ui/ : interface et client API partagés par Windows, macOS et Linux.

Les clients desktop se construisent depuis apps/desktop/ :

```sh
sh ./gradlew -p apps/desktop :windows:installDist :macos:installDist :linux:installDist
```

Les tâches de packaging Windows, macOS et Linux doivent être exécutées sur le système cible. Elles ne publient pas automatiquement les paquets.

## Backend et site

Le backend FastAPI est dans backend/ et doit être accessible en HTTPS. Ne placer aucune clé fournisseur dans un client.

## État fonctionnel

La parité est suivie dans docs/feature-parity.md et docs/platform-parity.md. Le client Linux partage l’interface desktop, mais la voix native, les notifications persistantes, les automatisations locales, les paquets signés et les tests sur distributions réelles restent à réaliser.
