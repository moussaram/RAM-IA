# Déploiement du site

Publier le contenu de `website/` à la racine du domaine. Les répertoires contenant `index.html` fournissent les routes propres ; `_redirects` cible un hébergement compatible Netlify et `.htaccess` Apache. Tester les mêmes règles avec l’hébergeur retenu avant publication.

## API

Par défaut, le client appelle `/api`. Configurer le proxy HTTPS de l’hébergement pour relayer `/api/*` vers le backend FastAPI en retirant le préfixe `/api`, ou définir `RAMIA_SITE_CONFIG.apiBaseUrl` dans `site-config.js` avec l’origine HTTPS réelle de l’API. Dans ce second cas, définir `RAMIA_CORS_ORIGINS` côté backend avec l’origine exacte du site. Ne pas utiliser de joker CORS.

L’authentification nécessite `RAMIA_JWT_SECRET`, SMTP complet pour le code de vérification, l’URL HTTPS publique et la base. La newsletter requiert aussi SMTP et une URL API publique HTTPS pour la double confirmation ; sans eux, le formulaire renvoie une erreur explicite.

## Publications et paiements

Ne pas publier le paquet APK debug du dépôt. Ajouter une release Android signée uniquement après validation et placer ses métadonnées de version, taille et date dans la page Téléchargements. Les clients Windows/macOS existent dans le dépôt et peuvent produire des distributions Java; leurs installateurs signés doivent encore être construits sur chaque OS. Le client Web est `website/assistant/`; il dépend du proxy API HTTPS configuré ci-dessus et n’est pas prêt pour production avant validation de l’authentification, des entitlements et du déploiement backend.

Le checkout backend actuel ne correspond pas aux prix affichés et ne gère que PRO. Les CTA payants restent donc en attente ; aligner forfaits, prix, devise, validations SasPay et entitlements côté serveur avant d’activer un checkout.

## Sitemap

Le domaine officiel n’étant pas renseigné, aucun sitemap avec une URL inventée n’est livré. Avec le vrai domaine HTTPS : `RAMIA_SITE_ORIGIN=https://domaine-officiel python generate_sitemap.py` depuis `website/`, puis publier `sitemap.xml`.

## Téléchargements Linux

La page `/telechargements/` lit les assets de la dernière GitHub Release publique du dépôt `moussaram/RAM-IA`. Les liens DEB, RPM et TAR.GZ restent désactivés tant que les fichiers correspondants ne sont pas présents dans une release. Pour publier une version, créer un tag `vX.Y.Z` après validation du code; le workflow `.github/workflows/publish-linux.yml` compile et publie les paquets x86_64 ainsi que leurs sommes SHA-256. Tester les artefacts sur les distributions cibles avant d'annoncer la disponibilité.
