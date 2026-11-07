# RAM IA

Assistant multiplateforme construit autour du client Android de référence et d’un backend commun.

## Clients

- `apps/android/` : Kotlin + Jetpack Compose, actions natives Android.
- `apps/windows/` : client desktop Java 17; voir [`docs/windows.md`](docs/windows.md).
- `apps/macos/` : client desktop Java 17; voir [`docs/macos.md`](docs/macos.md).
- `website/assistant/` : client Web de développement, authentifié et relié au backend commun.
- `shared/desktop-ui/` : code partagé par les deux clients desktop.

Windows/macOS se construisent depuis `apps/desktop/`, qui inclut les deux clients et le module UI partagé sans modifier les paramètres Gradle Android :

```sh
sh ./gradlew -p apps/desktop :windows:installDist :macos:installDist
```

Les tâches `:windows:packageMsi`, `:windows:packageExe`, `:macos:packageAppImage` et `:macos:packageDmg` utilisent `jpackage` et doivent s’exécuter sur le système d’exploitation cible. Elles ne publient pas automatiquement les paquets.

## Backend et site

Le backend FastAPI est dans `backend/`; son API doit être accessible en HTTPS. Voir [`backend/README.md`](backend/README.md) pour les secrets d’environnement et le lancement local. Ne placer aucune clé fournisseur dans un client.

Le site officiel est le contenu statique de `website/`. Configure son proxy `/api` et les origines CORS avant d’utiliser le compte Web; voir [`website/DEPLOYMENT.md`](website/DEPLOYMENT.md). La page téléchargements ne propose aucun fichier tant qu’un artefact réel n’a pas été produit et publié.

## État fonctionnel

La parité est suivie dans [`docs/feature-parity.md`](docs/feature-parity.md) et [`docs/platform-parity.md`](docs/platform-parity.md). Android n’a pas été modifié pour ajouter Windows/macOS/Web. Les clients desktop couvrent les parcours principaux et certaines actions système; voix, automatisations persistantes, paiements SasPay fonctionnels, plans Basic/Ultra complets, artefacts signés et tests sur appareils Windows/macOS restent à réaliser.
# RAM-IA
"# RAM-IA" 
