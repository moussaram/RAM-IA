# Sécurité — état et exigences de mise en production

Revue statique du dépôt le 8 octobre 2026. Ce document ne remplace pas un audit externe ni des tests sur le déploiement réel.

## Contrôles présents dans le code

- Les clients appellent une API HTTPS; le backend garde les secrets OpenAI et SasPay dans sa configuration serveur.
- Les mots de passe sont hachés avec scrypt; les codes de vérification sont hachés et temporisés; les tentatives d’authentification sont limitées par sujet.
- Les accès API vérifient le JWT et la session active/révoquée en base. Les refresh tokens sont stockés sous forme d’empreinte et renouvelés.
- Les lectures/écritures de données utilisateur sont, sur les routes examinées, filtrées par `user_id`.
- Les droits Pro et automatisations sont vérifiés côté backend. Le navigateur agent limite les destinations aux URL HTTPS publiques et demande confirmation pour les actions sensibles.
- SasPay n’active un abonnement qu’après vérification serveur du paiement, de son montant/devise et de son sens; la signature webhook inclut le corps brut et un horodatage.

## Limites et risques restants

- Le dépôt ne contient pas de `.env` de production. L’absence de secret repéré dans les sources n’établit pas l’état des variables de l’hébergeur ou d’anciens artefacts distribués.
- SQLite est configuré pour le prototype. Avant plusieurs workers ou utilisateurs en production, migrer vers une base serveur gérée, appliquer des migrations, contrôler les sauvegardes/restaurations et le chiffrement au repos.
- `RAMIA_JWT_SECRET`, SMTP, URL publique HTTPS, CORS, OpenAI et SasPay doivent être configurés dans un gestionnaire de secrets. `/health` ne valide pas la clé OpenAI auprès du fournisseur.
- Les plans FREE/PRO et l’activation SasPay sont codés; BASIC et ULTRA/AGENT ne forment pas une matrice de droits commerciale complète. Ne pas commercialiser les tarifs non raccordés.
- Les capacités Android (microphone, notifications, alarmes exactes, Accessibilité) nécessitent validation sur appareils et versions Android visés. Windows/macOS n’ont pas été testés sur leurs OS natifs.
- Effectuer analyse des dépendances, tests d’isolation inter-comptes, revue des limites de débit et test de restauration avant toute release.

## Secrets

La recherche de motifs de clés OpenAI/SasPay dans les fichiers texte du dépôt n’a trouvé aucune valeur ressemblant à un secret au moment de la revue. Les exemples `.env.example` sont des espaces réservés. Les fichiers binaires historiques et les secrets de l’environnement de déploiement nécessitent un scan dédié avant publication.
