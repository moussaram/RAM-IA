# Téléchargements RAM IA

La page publique `/telechargements/` détecte les fichiers de la dernière GitHub Release et n'active que les liens correspondant à des paquets réellement publiés.

## Linux

Le workflow `.github/workflows/publish-linux.yml` construit sur Ubuntu 22.04 avec Java 17 trois artefacts x86_64 :

- `ram-ia-linux-x64.deb` pour Debian, Ubuntu et distributions compatibles.
- `ram-ia-linux-x64.rpm` pour Fedora, RHEL et distributions compatibles.
- `ram-ia-linux-x64.tar.gz` contenant l'image d'application jpackage.
- `SHA256SUMS.txt` pour vérifier l'intégrité des téléchargements.

La publication est déclenchée par un tag Git `v*` ou manuellement depuis GitHub Actions. Le site récupère la dernière release publique via l'API GitHub. Tant qu'aucune release avec les fichiers attendus n'existe, les boutons restent désactivés : aucun lien de téléchargement fictif n'est affiché.

## Autres plateformes

L'APK debug n'est pas publié. Les installateurs Windows/macOS doivent être construits et validés sur leurs systèmes cibles avant d'ajouter des liens publics.
