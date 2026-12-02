# Builds et publication des applications RAM IA

## Déclenchement

Le workflow `.github/workflows/multiplatform-release.yml` :
- se lance automatiquement lorsqu'un tag commençant par `v` est poussé;
- peut être lancé manuellement depuis GitHub Actions pour vérifier les compilations;
- compile chaque cible sur son système d'exploitation GitHub Actions;
- publie les artefacts comme préversion GitHub Release lorsque le déclencheur est un tag.

Pour publier une version de test :

```bash
git tag v0.1.1-beta.1
git push origin v0.1.1-beta.1
```

Le workflow attend que les quatre jobs Android, Windows, macOS et Linux réussissent avant de créer la Release.

## Fichiers générés

| Plateforme | Artefact |
|---|---|
| Android | `RAM-IA-Android-debug.apk` (APK debug de test) |
| Windows | Installateurs EXE et MSI produits par `jpackage` |
| macOS | Image disque DMG produite par `jpackage` |
| Linux | Archive portable TAR.GZ x86_64 contenant la distribution Java |

Linux utilise le client desktop partagé avec la cible Windows pour produire la distribution Java portable. L'archive nécessite Java 17 ou ultérieur sur la machine cible.

## Page officielle

La page `/telechargements/` charge la dernière GitHub Release depuis l'API publique GitHub. Elle sélectionne les fichiers correspondant à la plateforme, puis affiche la version, la taille, la date et un lien direct vers le fichier réel. Si aucune Release ou aucun fichier compatible n'existe, le bouton reste désactivé.

## Conditions avant une version stable

Les publications actuelles sont volontairement marquées **préversions** :
- Android utilise une APK debug et non un APK release signé avec une clé de production;
- les exécutables Windows doivent recevoir une signature Authenticode;
- l'application macOS doit être signée Developer ID et notarisée par Apple;
- les installations doivent être testées sur des machines propres et sur les architectures réellement annoncées;
- les parcours de connexion, de conversation et les fonctions natives doivent être validés sur chaque plateforme.

Ne transforme pas le workflow en release stable et ne retire pas le statut préversion avant ces contrôles. Les secrets de signature doivent être ajoutés aux GitHub Actions Secrets; aucune clé privée ne doit être commitée dans le dépôt.
