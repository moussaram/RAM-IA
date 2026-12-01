# Déploiement du site

Publier le contenu de `website/` à la racine du domaine. Les répertoires contenant `index.html` fournissent les routes propres ; `_redirects` cible un hébergement compatible Netlify et `.htaccess` Apache. Tester les mêmes règles avec l’hébergeur retenu avant publication.

## API

Par défaut, le client appelle `/api`. Configurer le proxy HTTPS de l’hébergement pour relayer `/api/*` vers le backend FastAPI en retirant le préfixe `/api`, ou définir `RAMIA_SITE_CONFIG.apiBaseUrl` dans `site-config.js` avec l’origine HTTPS réelle de l’API (par exemple `https://api.example.com`). Pour un backend servi à la racine du même domaine, définir explicitement `apiBaseUrl: ""`. Dans le cas d’une API sur un domaine distinct, définir `RAMIA_CORS_ORIGINS` côté backend avec l’origine exacte du site. Ne pas utiliser de joker CORS.

Pour OAuth, `RAMIA_API_PUBLIC_URL` doit être l’URL publique exacte à laquelle le callback API est joignable : avec un proxy qui expose l’API sous `/api`, inclure ce préfixe (par exemple `https://site.example.com/api`); avec une API exposée à la racine ou sur son propre domaine, utiliser son origine sans chemin supplémentaire. `RAMIA_WEB_BASE_URL` doit être l’origine HTTPS du site qui reçoit le retour navigateur. Les URL de callback enregistrées chez Google, GitHub et Apple doivent correspondre exactement à la valeur publique résultante.

L’authentification nécessite `RAMIA_JWT_SECRET`, SMTP complet pour le code de vérification, l’URL HTTPS publique et la base. La newsletter requiert aussi SMTP et une URL API publique HTTPS pour la double confirmation ; sans eux, le formulaire renvoie une erreur explicite.

## Publications et paiements

Ne pas publier le paquet APK debug du dépôt. Ajouter une release Android signée uniquement après validation et placer ses métadonnées de version, taille et date dans la page Téléchargements. Les clients Windows/macOS existent dans le dépôt et peuvent produire des distributions Java; leurs installateurs signés doivent encore être construits sur chaque OS. Le client Web est `website/assistant/`; il dépend du proxy API HTTPS configuré ci-dessus et n’est pas prêt pour production avant validation de l’authentification, des entitlements et du déploiement backend.

Le checkout PRO est maintenant relié à SasPay depuis Web, Android et desktop. Le backend fixe lui-même les montants (23 000 XOF en Mobile Money, 40 USD par carte), vérifie le paiement auprès du fournisseur avant d’activer 30 jours de PRO, et expose la reprise idempotente d’une création dont la réponse aurait expiré. Le site affiche le lien de paiement uniquement sur un domaine HTTPS `.saspay.me` et revient vers `/assistant/?payment_id=...`.

Avant d’activer les paiements en production, configurer `SASPAY_API_KEY`, `SASPAY_WEBHOOK_SECRET`, `SASPAY_API_BASE_URL` et `RAMIA_PUBLIC_BASE_URL` (origine HTTPS du site qui sert `/assistant/`). Configurer le webhook SasPay vers `/payments/webhook`, tester les scénarios SUCCESS/PENDING/FAILED, les délais réseau, la reprise avec la même clé d’idempotence et le retour navigateur dans la sandbox SasPay. Ne jamais considérer le retour navigateur seul comme une preuve de paiement ; seul le statut vérifié par le backend active PRO. Le renouvellement est manuel : aucun prélèvement récurrent n’est revendiqué.

## Sitemap

Le domaine officiel n’étant pas renseigné, aucun sitemap avec une URL inventée n’est livré. Avec le vrai domaine HTTPS : `RAMIA_SITE_ORIGIN=https://domaine-officiel python generate_sitemap.py` depuis `website/`, puis publier `sitemap.xml`.

## Téléchargements Linux

La page `/telechargements/` lit les assets de la dernière GitHub Release publique du dépôt `moussaram/RAM-IA`. Les liens DEB, RPM et TAR.GZ restent désactivés tant que les fichiers correspondants ne sont pas présents dans une release. Pour publier une version, créer un tag `vX.Y.Z` après validation du code; le workflow `.github/workflows/publish-linux.yml` compile et publie les paquets x86_64 ainsi que leurs sommes SHA-256. Tester les artefacts sur les distributions cibles avant d'annoncer la disponibilité.
