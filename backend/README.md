# RAM IA API

API REST FastAPI avec SQLite pour le premier incrément. Le schéma stocke les identifiants internes aléatoires, états email, sessions (empreinte du refresh token), abonnements, paiements, quotas, conversations, mémoires, tâches et journaux d’action.

## Déploiement Render et variables API

Le dépôt contient un Blueprint à la racine (`render.yaml`) qui décrit le service Docker, son contrôle de santé, le disque persistant et les variables utilisées par le backend. Le Dockerfile racine construit le site et l'API ensemble sur le même domaine.

### Variables et fournisseurs reconnus

| Groupe | Variables principales | Utilisation |
|---|---|---|
| Runtime / sécurité | `RAMIA_ENV`, `RAMIA_JWT_SECRET`, `RAMIA_DATABASE_PATH`, `RAMIA_LOG_LEVEL` | Démarrage, sessions, SQLite persistant et logs |
| URLs / CORS | `RAMIA_PUBLIC_BASE_URL`, `RAMIA_API_PUBLIC_URL`, `RAMIA_WEB_BASE_URL`, `RAMIA_CORS_ORIGINS` | Liens de retour OAuth et accès navigateur |
| OpenAI | `OPENAI_BASE_URL`, `OPENAI_API_KEY`, `RAMIA_OPENAI_*_MODEL`, `RAMIA_OPENAI_TTS_VOICE` | Chat, agent navigateur, transcription et voix |
| Google OAuth | `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | Connexion Google |
| GitHub OAuth | `GITHUB_CLIENT_ID`, `GITHUB_CLIENT_SECRET` | Connexion GitHub |
| Apple OAuth | `APPLE_CLIENT_ID`, `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` | Connexion Apple |
| SMTP | `RAMIA_SMTP_HOST`, `RAMIA_SMTP_PORT`, `RAMIA_SMTP_USER`, `RAMIA_SMTP_PASSWORD`, `RAMIA_SMTP_FROM` | Vérification e-mail et newsletter |
| SasPay | `SASPAY_API_BASE_URL`, `SASPAY_API_KEY`, `SASPAY_WEBHOOK_SIGNING_SECRET` | Paiements et vérification serveur |

### Mise en place sur Render

1. Dans le Dashboard Render, ouvrir le service RAM IA puis **Environment**.
2. **Important :** le fichier `render.yaml` n'est pas lu automatiquement par un service Web créé manuellement. C'est un Blueprint séparé. Pour un service existant, importer les clés dans **Environment → Add variable → Import from .env** à partir du fichier [`backend/.env.example`](https://github.com/moussaram/RAM-IA/blob/main/backend/.env.example), ou configurer le service via un Blueprint Render après avoir vérifié que la synchronisation ne créera pas un second service de production.
3. L'import du modèle crée les noms de variables, pas les identifiants des fournisseurs. Renseigner les vraies valeurs pour les clés secrètes ; ne pas laisser les champs requis vides. `RAMIA_JWT_SECRET` doit contenir au moins 32 caractères aléatoires. Le Blueprint racine `render.yaml` utilise `generateValue: true` pour demander à Render de générer cette clé.
4. Les variables `sync: false` sont des secrets externes et doivent être fournies manuellement : clés OpenAI, identifiants OAuth Google/GitHub/Apple, SMTP et SasPay. Render ne peut pas les deviner à partir du code.
5. Pour un Blueprint créé à partir de `render.yaml`, Render demande les valeurs des variables marquées `sync: false` lors de la création. Pour un Blueprint déjà existant, Render ignore les nouveaux placeholders `sync: false` lors d'une synchronisation : ajouter ces nouveaux secrets manuellement dans le Dashboard.
6. Vérifier que le disque persistant est monté sur `/data` et que `RAMIA_DATABASE_PATH=/data/ramia.sqlite3`.
7. Enregistrer les variables avec **Save, rebuild, and deploy**.

Render injecte automatiquement `PORT` dans le conteneur. Le Dockerfile utilise cette variable ; ne pas créer une variable `PORT` fixe dans le Dashboard.

**Attention au plan Render :** le Blueprint déclare un disque persistant `/data` parce que RAM IA stocke actuellement ses comptes et sessions dans SQLite. Les disques persistants ne sont pas disponibles sur les instances Free ; ce service doit donc utiliser un plan payant compatible avec disque, ou migrer d'abord vers une base PostgreSQL managée avant de retirer le disque. Ne supprime pas le disque d'une instance en production sans migration et sauvegarde de la base.

Les instances Free Render bloquent les connexions SMTP sortantes sur les ports 25, 465 et 587. Le SMTP actuel ne pourra donc pas envoyer les codes e-mail depuis une instance Free sur ces ports. Pour rester sur Free, il faudra intégrer un fournisseur d'e-mail via API HTTPS ou utiliser un port SMTP alternatif explicitement pris en charge par le fournisseur et Render. Ne remplace pas le port au hasard.

### Vérification après déploiement

- `GET /health` vérifie que le serveur répond et affiche uniquement des indicateurs booléens de configuration.
- `GET /health/integrations` affiche les fournisseurs reconnus et les noms des variables manquantes, sans jamais renvoyer leurs clés ni leurs secrets.
- `/docs` expose le schéma OpenAPI de l'API.

Un fournisseur affiché comme non configuré signifie qu'au moins une de ses variables est absente ou vide. Les fournisseurs sont facultatifs au démarrage : l'API reste disponible, mais la fonction concernée répondra qu'elle n'est pas configurée. En production, le démarrage est bloqué si le secret JWT fait moins de 32 caractères ou si les URL publiques ne sont pas HTTPS.

### Limites fonctionnelles actuelles

Les réseaux sociaux, Supabase, Google Search API distincte, et d'autres fournisseurs ne sont pas des intégrations backend actives dans cette version du dépôt. Ne crée pas de variables fictives pour ces services : leurs connecteurs doivent d'abord être implémentés et testés. La recherche Web actuelle est fournie par l'outil `web_search` du modèle OpenAI ; le navigateur utilise Playwright. Le module vision est désactivé et n'a pas encore de fournisseur externe dédié.

## Démarrer localement

```sh
cd backend
python -m venv .venv
. .venv/bin/activate
pip install -e .
cp .env.example .env
# définir RAMIA_JWT_SECRET comme secret aléatoire >= 32 caractères, OPENAI_API_KEY et SMTP
set -a; . ./.env; set +a
PYTHONPATH=api uvicorn ramia.main:app --host 127.0.0.1 --port 8000
```

## Conteneur de déploiement

Le `Dockerfile` fournit l’image ASGI, écoute sur `PORT` (8000 par défaut) et écrit SQLite dans `/data/ramia.sqlite3`. Construire depuis la racine du dépôt avec `docker build -f backend/Dockerfile -t ramia-api ./backend`. Sur l’hébergeur, monter un volume persistant sur `/data`, terminer TLS avec son ingress/proxy et configurer les secrets `OPENAI_API_KEY`, `RAMIA_JWT_SECRET` (32 caractères aléatoires minimum) et les identifiants SMTP. Régler aussi `RAMIA_PUBLIC_BASE_URL` sur l’URL HTTPS publique. L’image écoute en HTTP derrière le proxy TLS ; ne l’exposer publiquement qu’au travers de cet ingress. Garder un seul worker tant que SQLite est utilisé.

Une fois l’hébergeur choisi, compiler Android avec son URL publique réelle depuis la racine du dépôt : `./gradlew -PramiaApiBaseUrl=https://<domaine-public> :app:assembleDebug`. Ne jamais mettre `OPENAI_API_KEY` dans les propriétés Gradle ou l’APK.

`GET /health` indique si le cerveau OpenAI est configuré, pas si la clé et le compte fournisseur fonctionnent. La documentation OpenAPI est disponible à `/docs` quand le serveur est démarré.

Le cerveau conversationnel se présente comme RAM IA ; OpenAI est un fournisseur technique. À chaque tour, RAM récupère dans SQLite les fiches de connaissance propres au projet, les mémoires explicites du compte authentifié et les échanges antérieurs pertinents. Les mémoires restent isolées par utilisateur et peuvent être consultées, ajoutées, modifiées ou supprimées depuis l’espace Mémoires. `POST /agent/turn` envoie jusqu’à 20 messages de contexte, active `web_search` et expose une liste stricte d’outils. Il ne lance jamais les actions téléphone : il renvoie des propositions à Android. L’application enregistre le plan, demande confirmation et appelle un exécuteur limité aux intents Android disponibles. Les étapes qui ouvrent une autre application sont traitées une par une, avec retour dans RAM et nouvelle confirmation avant l’étape suivante.

### Agent navigateur Playwright

Pour une mission qui nécessite d’ouvrir et de manipuler des pages, Responses choisit `start_browser_mission`. Le backend pilote Chromium avec Playwright et l’outil `computer` d’OpenAI : captures d’écran, clics, défilement, navigation, saisies et vérification visuelle du résultat. Le parcours est limité à 12 réponses du modèle, 20 actions par appel et quatre minutes. `RAMIA_OPENAI_BROWSER_MODEL` choisit le modèle (défaut `gpt-5.6-sol`).

`POST /agent/browser/mission` et `POST /agent/browser/{session_id}/confirm` demandent une session authentifiée et Pro. Une session Chromium isolée par compte reste en mémoire entre les tours et expire après 30 minutes d’inactivité. Elle n’utilise pas les cookies Android et ne stocke ni cookies ni mots de passe sur disque; un redémarrage du serveur ferme les sessions. Reconstruire cette image Docker installe Playwright et Chromium. Garder un seul worker et prévoir davantage de mémoire que pour l’API seule.

Le navigateur n’accepte que les URL HTTPS publiques; les IP privées et les hôtes locaux sont bloqués. Les pages sont traitées comme des données non fiables. RAM suspend toute saisie hors champ de recherche et tout clic sur un contrôle à risque jusqu’à confirmation dans l’application. Si la page change après l’aperçu, la confirmation expire. Les mots de passe, codes de vérification et données de paiement ne sont jamais saisis par RAM. Une confirmation n’autorise que l’action affichée.

L’entrée vocale utilise l’API Audio Transcriptions d’OpenAI et la voix de sortie l’API Audio Speech. Configurer `OPENAI_API_KEY` uniquement dans l’environnement secret du backend. `RAMIA_OPENAI_CHAT_MODEL`, `RAMIA_OPENAI_STT_MODEL`, `RAMIA_OPENAI_TTS_MODEL` et `RAMIA_OPENAI_TTS_VOICE` permettent de choisir les modèles/voix. Le téléphone capture du PCM, ferme automatiquement le tour après 1,2 seconde de silence, puis envoie un WAV à `/voice/transcribe`. RAM IA ne persiste pas cette capture. En mode parole, un captureur reste actif pendant la synthèse pour détecter une interruption vocale ; l’annulation d’écho Android est activée si l’appareil la prend en charge. Le bouton central reste aussi une commande d’interruption explicite.

Les réseaux sociaux n’ont pas d’API/OAuth configurée : RAM ouvre l’application et prépare des brouillons, mais la publication finale est manuelle. L’AccessibilityService Android doit être activé par l’utilisateur ; il lit à la demande le dernier écran externe disponible et ne pilote pas de clics.

## Routes livrées

- Authentification : `POST /auth/register`, `/auth/verify-email`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `GET /me`
- Conversations : `POST/GET /conversations`, `GET /conversations/{id}`, `POST /conversations/{id}/messages` (historique récent inclus dans chaque appel au cerveau)
- Voix : `POST /voice/transcribe` (WAV multipart, session authentifiée) et `POST /voice/speech` (MP3, session authentifiée)
- Usage/plan : `GET /usage`, `GET /subscription`
- Agent : `POST /agent/turn` (outils + propositions), `POST /agent/browser/mission`, `POST /agent/browser/{session_id}/confirm`, `POST /agent/tasks`, `GET /agent/tasks`, `GET /agent/tasks/{id}`, `POST /agent/tasks/{id}/confirm`
- Mémoire : `GET/POST /memories`, `PUT/DELETE /memories/{id}`
- Paiement : checkout SasPay (`POST /subscription/checkout`), état de paiement, webhook HMAC et vérification serveur avant activation PRO.
- Newsletter : `POST /newsletter/subscribe` demande une confirmation par e-mail, avec lien unique à durée limitée et désinscription. Nécessite SMTP complet et `RAMIA_PUBLIC_BASE_URL` HTTPS ; les soumissions sont limitées par adresse.

Les requêtes protégées utilisent `Authorization: Bearer <access_token>`. Les mots de passe sont hachés avec scrypt. L’email doit être confirmé avant ouverture de session. Aucun quota n’est décompté si le fournisseur IA est indisponible. Ne pas exposer SQLite directement en production ; prévoir PostgreSQL, migrations versionnées, TLS, sauvegarde et limitation de débit avant release.

Pour le site officiel, configurer `RAMIA_CORS_ORIGINS` avec les origines HTTPS exactes si le navigateur appelle un autre domaine. Avec un proxy `/api` même origine, CORS n’est pas nécessaire. Le checkout reste PRO uniquement et ses montants actuels ne correspondent pas au tarif web affiché ; aucun CTA web ne lance donc de paiement.


### Abonnements PRO via SasPay

Le checkout est créé uniquement par le backend avec `SASPAY_API_KEY`; Android ne reçoit que l’identifiant local, l’état et l’URL hébergée éventuelle. Définir `SASPAY_WEBHOOK_SIGNING_SECRET` avec le secret du webhook configuré dans SasPay, ainsi que `RAMIA_PUBLIC_BASE_URL` en HTTPS. Les événements `transaction.success` sont authentifiés sur le corps brut et leur horodatage HMAC-SHA256, puis le backend appelle `/payments/{id}/verify/` et valide le statut, le sens entrant, le montant et la devise avant d’activer PRO. Les callbacks sont idempotents; un retour navigateur ou un clic n’active jamais l’abonnement.

Tarifs : 23 000 XOF/mois au Bénin via MTN MoMo, Moov Money ou Celtiis Cash; 40,00 USD/mois par carte. Le backend transmet le mode de frais `DEDUCTED`; vérifiez dans le tableau SasPay que l’option d’override des frais l’autorise afin que le prix affiché reste le montant débité. Les abonnements sont accordés par période de 30 jours après paiement vérifié. L’API publique SasPay consultée n’expose pas d’API de prélèvement récurrent : le renouvellement exige un nouveau paiement de l’utilisateur; un paiement échoué ne modifie pas une période déjà active.
