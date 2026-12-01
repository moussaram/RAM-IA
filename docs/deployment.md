# Déploiement — prérequis de release

RAM IA n’est pas prêt à être déployé publiquement avec la configuration présente dans le dépôt.

## Backend

1. Choisir un hébergeur et une base de production (PostgreSQL recommandé avant le multi-utilisateur); définir une politique de migration, sauvegarde et restauration.
2. Injecter via le gestionnaire de secrets `RAMIA_JWT_SECRET` (au moins 32 caractères aléatoires), `OPENAI_API_KEY`, SMTP et `RAMIA_PUBLIC_BASE_URL` HTTPS. SasPay exige en plus sa clé et son secret de signature webhook. Pour OAuth, définir `RAMIA_API_PUBLIC_URL`, `RAMIA_WEB_BASE_URL`, les identifiants Google et GitHub et les quatre secrets Apple; enregistrer les trois URL de callback exactes dans les consoles fournisseurs.
3. Configurer précisément CORS ou un proxy `/api` same-origin, TLS, limites de débit, journalisation sans contenu sensible, supervision et alertes.
4. Tester l’inscription/confirmation email, renouvellement/révocation de session, quotas, isolation des comptes, webhooks SasPay et restauration sur environnement de préproduction.

Le backend actuel utilise SQLite; conserver un seul worker tant que ce choix est maintenu. Ne pas considérer `/health` comme test d’authentification OpenAI ou de paiement.

### URLs de retour OAuth pour l’instance Render actuelle

Le site et l’API RAM IA utilisent la même origine : `https://ram-ia.onrender.com`. Définir `RAMIA_API_PUBLIC_URL` et `RAMIA_WEB_BASE_URL` sur cette origine. Enregistrer exactement les URL suivantes dans les consoles des fournisseurs :

- Google : `https://ram-ia.onrender.com/auth/oauth/google/callback`
- GitHub : `https://ram-ia.onrender.com/auth/oauth/github/callback`
- Apple : `https://ram-ia.onrender.com/auth/oauth/apple/callback`

Le site utilise par défaut les routes API sur la même origine, sans préfixe `/api`. Si le site est déplacé sur un domaine distinct, définir `RAMIA_WEB_BASE_URL` et `apiBaseUrl` en conséquence. Pour Apple, déclarer aussi le domaine et l’URL de retour dans la configuration Sign in with Apple du Services ID.

## Clients et site

- Android : définir `ramiaApiBaseUrl` en HTTPS, construire APK/AAB, signer avec une clé de release protégée, puis tester permissions, micro, notifications, liens de paiement et automatisations sur appareil.
- Windows/macOS : les JAR et distributions Gradle ne sont pas des installateurs signés. Générer les paquets sur les OS cibles, signer (Authenticode / Developer ID), notariser macOS et tester sur machine propre.
- Web : configurer le proxy HTTPS `/api`, CORS si cross-origin, domaine et en-têtes de sécurité. Les téléchargements restent absents tant que les artefacts signés ne sont pas publiés.
- Fixer un numéro de version unique et fournir uniquement les artefacts construits depuis le commit/source validé. Ne pas afficher de bouton de téléchargement vers un fichier inexistant.

Les services tiers, certificats et comptes de signature n’étaient pas accessibles dans l’audit local; aucun déploiement ni paiement réel n’a été tenté.
