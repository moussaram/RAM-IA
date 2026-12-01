# RAM IA API

API REST FastAPI avec SQLite pour le premier incrément. Le schéma stocke les identifiants internes aléatoires, états email, sessions (empreinte du refresh token), abonnements, paiements, quotas, conversations, mémoires, tâches et journaux d’action.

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

Le `Dockerfile` fournit l’image ASGI, écoute sur `PORT` (8000 par défaut) et écrit SQLite dans `/data/ramia.sqlite3`. Construire depuis la racine du dépôt avec `docker build -f backend/Dockerfile -t ramia-api ./backend`. Sur l’hébergeur, monter un volume persistant sur `/data`, terminer TLS avec son ingress/proxy et configurer les secrets `OPENAI_API_KEY`, `RAMIA_JWT_SECRET` (32 caractères aléatoires minimum) et les identifiants SMTP. Régler aussi `RAMIA_PUBLIC_BASE_URL` sur l’origine HTTPS du site public qui sert `/assistant/` (retour navigateur SasPay). Configurer `SASPAY_API_KEY`, `SASPAY_WEBHOOK_SECRET` et, si nécessaire, `SASPAY_API_BASE_URL`. Le webhook fournisseur doit pointer vers `/payments/webhook`. L’image écoute en HTTP derrière le proxy TLS ; ne l’exposer publiquement qu’au travers de cet ingress. Garder un seul worker tant que SQLite est utilisé.

Une fois l’hébergeur choisi, compiler Android avec son URL publique réelle depuis la racine du dépôt : `./gradlew -PramiaApiBaseUrl=https://<domaine-public> :app:assembleDebug`. Ne jamais mettre `OPENAI_API_KEY` dans les propriétés Gradle ou l’APK.

`GET /health` indique si le cerveau OpenAI est configuré, pas si la clé et le compte fournisseur fonctionnent. La documentation OpenAPI est disponible à `/docs` quand le serveur est démarré.

Le cerveau conversationnel se présente comme RAM IA ; OpenAI est un fournisseur technique. À chaque tour, RAM récupère dans SQLite les fiches de connaissance propres au projet, les mémoires explicites du compte authentifié et les échanges antérieurs pertinents. Lorsque SQLite est compilé avec FTS5, les anciennes conversations sont indexées en texte intégral avec des déclencheurs SQLite et recherchées par pertinence ; une recherche lexicale bornée reste disponible si FTS5 n’est pas présent. Les résultats de session restent strictement filtrés par compte et excluent la conversation en cours. Les mémoires restent isolées par utilisateur et peuvent être consultées, ajoutées, modifiées ou supprimées depuis l’espace Mémoires. `POST /agent/turn` envoie jusqu’à 20 messages de contexte, active `web_search` et expose une liste stricte d’outils. Il ne lance jamais les actions téléphone : il renvoie des propositions à Android. L’écran Jarvis principal reçoit aussi ces propositions, affiche un dialogue de confirmation et appelle le même orchestrateur Android avec un exécuteur limité aux intents disponibles ; les actions confirmées sont journalisées avant que RAM annonce leur résultat. Les étapes qui ouvrent une autre application sont traitées une par une, avec retour dans RAM et nouvelle confirmation avant l’étape suivante.

### Agent navigateur Playwright

Pour une mission qui nécessite d’ouvrir et de manipuler des pages, Responses choisit `start_browser_mission`. Le backend pilote Chromium avec Playwright et l’outil `computer` d’OpenAI : captures d’écran, clics, défilement, navigation, saisies et vérification visuelle du résultat. Le parcours est limité à 12 réponses du modèle, 20 actions par appel et quatre minutes. `RAMIA_OPENAI_BROWSER_MODEL` choisit le modèle (défaut `gpt-5.6-sol`).

`POST /agent/browser/mission` et `POST /agent/browser/{session_id}/confirm` demandent une session authentifiée et Pro. Une session Chromium isolée par compte reste en mémoire entre les tours et expire après 30 minutes d’inactivité. Elle n’utilise pas les cookies Android et ne stocke ni cookies ni mots de passe sur disque; un redémarrage du serveur ferme les sessions. Reconstruire cette image Docker installe Playwright et Chromium. Garder un seul worker et prévoir davantage de mémoire que pour l’API seule.

Le navigateur n’accepte que les URL HTTPS publiques; les IP privées et les hôtes locaux sont bloqués. Les pages sont traitées comme des données non fiables. RAM suspend toute saisie hors champ de recherche et tout clic sur un contrôle à risque jusqu’à confirmation dans l’application. Si la page change après l’aperçu, la confirmation expire. Les mots de passe, codes de vérification et données de paiement ne sont jamais saisis par RAM. Une confirmation n’autorise que l’action affichée.

L’entrée vocale utilise l’API Audio Transcriptions d’OpenAI et la voix de sortie l’API Audio Speech. Configurer `OPENAI_API_KEY` uniquement dans l’environnement secret du backend. `RAMIA_OPENAI_CHAT_MODEL`, `RAMIA_OPENAI_STT_MODEL`, `RAMIA_OPENAI_TTS_MODEL` et `RAMIA_OPENAI_TTS_VOICE` permettent de choisir les modèles/voix. Le téléphone capture du PCM, ferme automatiquement le tour après 1,2 seconde de silence, puis envoie un WAV à `/voice/transcribe`. RAM IA ne persiste pas cette capture. En mode parole, un captureur reste actif pendant la synthèse pour détecter une interruption vocale ; l’annulation d’écho Android est activée si l’appareil la prend en charge. Le bouton central reste aussi une commande d’interruption explicite.

Les réseaux sociaux n’ont pas d’API/OAuth configurée : RAM ouvre l’application et prépare des brouillons, mais la publication finale est manuelle. L’AccessibilityService Android doit être activé par l’utilisateur ; il lit à la demande le dernier écran externe disponible et ne pilote pas de clics.

### Connexion sociale Google, GitHub et Apple

Le site propose les trois fournisseurs sur les pages `/inscription/` et `/connexion/`. Le backend valide les jetons/identités côté serveur, exige une adresse e-mail vérifiée, rattache une identité à un compte existant sur correspondance d’adresse vérifiée et crée un compte Free si nécessaire. Le rattachement ne réactive jamais un compte suspendu, bloqué ou désactivé : seuls les états `email_pending_verification`, `email_verified` et `account_active` sont admissibles. Le retour navigateur utilise un code à usage unique valable trois minutes, échangé contre les jetons de session ; aucun jeton de session n’est placé dans l’URL.

Configurer `RAMIA_API_PUBLIC_URL` avec l’origine HTTPS du backend et `RAMIA_WEB_BASE_URL` avec l’origine HTTPS du site. Dans les consoles OAuth, enregistrer exactement les URL de retour `https://<api>/auth/oauth/google/callback`, `https://<api>/auth/oauth/github/callback` et `https://<api>/auth/oauth/apple/callback`. Définir `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET`, `GITHUB_CLIENT_ID`/`GITHUB_CLIENT_SECRET` et les quatre variables Apple `APPLE_CLIENT_ID` (Services ID), `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` (contenu PEM de la clé .p8). La connexion Apple utilise `form_post`; son cookie d’état est sécurisé, SameSite=None et HTTPS uniquement. Ne jamais placer ces secrets dans le site ou les applications clientes.

## Routes livrées

- Authentification : `GET /auth/oauth/google`, `/auth/oauth/github`, `/auth/oauth/apple` et leurs callbacks, `POST /auth/oauth/exchange`, `POST /auth/register`, `/auth/verify-email`, `/auth/forgot-password`, `/auth/reset-password`, `/auth/login`, `/auth/refresh`, `/auth/logout`, `GET /me`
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


### Runtime d’agent (premier incrément réel)

Le runtime ajoute des compétences procédurales persistantes par compte (GET /agent/skills, GET/PUT/DELETE /agent/skills/{name}), un espace de travail isolé par utilisateur (GET /agent/workspace, GET/PUT /agent/workspace/file) et un terminal volontairement limité en lecture seule (POST /agent/terminal/read-only). Les compétences sont enregistrées dans SQLite et ne sont jamais partagées entre comptes. Les fichiers sont limités à 256 Ko, les compétences à 48 Ko et les chemins sont confinés au répertoire utilisateur sous RAMIA_WORKSPACE_ROOT (défaut /data/workspaces). Le terminal n’accepte que pwd, ls, find, cat, grep, head, tail, wc et un sous-ensemble de commandes Git en lecture seule, sans shell ni redirection. Il ne s’agit pas encore d’un bac à sable d’exécution arbitraire : aucune commande de modification ou d’installation de paquet n’est exposée.

Le moteur Agent utilise maintenant un registre central de fonctions serveur : `workspace_list`, `workspace_read` et `skills_search` en lecture, plus `skills_save` en écriture uniquement lorsque le message courant demande explicitement de sauvegarder/créer une compétence. Les appels sont exécutés dans une boucle Responses multi-tours bornée à 6 réponses et 12 appels d’outils par tour utilisateur. Chaque exécution reçoit l’identifiant du compte authentifié ; les sorties sont limitées en taille. Les actions Android et navigateur restent des propositions transmises au client, jamais des actions exécutées directement par le backend. Le modèle peut rechercher les Skills existantes et en créer une nouvelle uniquement si le message courant demande explicitement de sauvegarder/créer une compétence. Cette écriture est cloisonnée au compte et rejette plusieurs formats courants de clés/tokens ; elle ne déclenche pas d'apprentissage silencieux ni d'auto-promotion à partir de contenus de pages. Les clients n’ont pas encore d’interface de gestion des compétences/espace de travail. Les sous-agents, l’adaptateur MCP HTTP JSON-RPC, la passerelle Telegram, le worker de rappels et le sandbox Python distant disposent maintenant d’un premier incrément décrit ci-dessous. Les transports MCP avec sessions/SSE, les autres messageries, les fournisseurs multiples, le terminal interactif généraliste et la parité des interfaces restent des chantiers distincts.


### Sandbox isolé, sous-agents, automatisations et connecteurs (incrément en cours)

**Sandbox Python isolé.** Le processus API ne lance jamais directement le code utilisateur. POST /agent/sandbox/execute exige un abonnement PRO, confirmed=true, un fichier main.py et un service distant HTTPS configuré avec RAMIA_SANDBOX_URL et RAMIA_SANDBOX_HMAC_SECRET. Le service autonome se trouve dans sandbox/ et doit être déployé sur un hôte jetable dédié disposant de Docker. Il crée un conteneur éphémère sans réseau, racine en lecture seule, utilisateur non-root, 256 Mo de mémoire, 0,5 CPU, 64 PIDs maximum, capacités Linux supprimées et nettoyage après exécution. Ne jamais monter le socket Docker ni des volumes de données de production dans les conteneurs utilisateurs. Le service runner lui-même accède au daemon Docker : il doit être séparé de l'API, isolé du réseau de production et ne contenir aucun secret applicatif. Tant que les deux variables sandbox ne sont pas configurées, l'exécution est refusée.

**Sous-agents.** delegate_task peut déléguer au maximum deux tâches par tour à des rôles bornés (researcher, planner, reviewer, coder). Chaque sous-agent reçoit seulement sa mission et un contexte limité ; il n'a aucun outil, aucune action locale et aucun secret. Le résultat est une proposition à vérifier par RAM IA.

**Automatisations persistantes.** Un worker SQLite mono-processus vérifie les déclencheurs planifiés toutes les cinq secondes. Dans cette version, il ne traite que notification.remind et persiste les événements dans agent_notifications. L'application peut les lire via GET /notifications/inbox et acquitter via POST /notifications/{id}/ack. Il faut conserver un seul worker Uvicorn avec SQLite ; pour plusieurs réplicas, déplacer ce worker vers un processus dédié et migrer vers PostgreSQL avec verrous transactionnels.

**MCP.** Le connecteur HTTP JSON-RPC est configuré avec RAMIA_MCP_PRIMARY_URL, RAMIA_MCP_PRIMARY_TOKEN et une liste stricte RAMIA_MCP_ALLOWED_TOOLS séparée par des virgules. Le catalogue est visible via GET /connectors/mcp/tools; POST /connectors/mcp/call exige confirmed=true et un nom explicitement autorisé. Ce premier adaptateur accepte les réponses JSON stateless ; les transports SSE/session MCP ne sont pas encore pris en charge.

**Telegram.** Configurer RAMIA_TELEGRAM_BOT_TOKEN et un RAMIA_TELEGRAM_WEBHOOK_SECRET aléatoire. L'utilisateur authentifié demande un code avec POST /messaging/telegram/pair, puis envoie /pair CODE au bot. Le webhook /webhooks/telegram vérifie le secret Telegram et rattache le chat au compte. Les messages reçus utilisent le moteur RAM IA ; les actions proposées ne sont jamais exécutées depuis Telegram et doivent être confirmées dans l'application. Les passerelles Discord et autres messageries ne sont pas encore connectées.

**Vision et contrat multiplateforme.** POST /vision/analyze utilise maintenant le modèle vision configuré et reste soumis au consentement explicite déjà exigé par l'API. GET /agent/capabilities publie un manifeste commun pour Android, Windows, macOS et Web ; ce manifeste ne signifie pas que chaque interface native a déjà intégré chaque fonctionnalité. Les adaptateurs UI et les tests de parité restent à terminer.
