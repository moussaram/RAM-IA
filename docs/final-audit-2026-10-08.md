# Audit technique RAM IA — 8 octobre 2026

## Résumé

Le dépôt contient quatre formes de clients, mais leur présence ne signifie pas quatre applications prêtes pour la production. L’architecture partage effectivement le backend FastAPI (comptes, conversations, mémoire, agent, quotas, tâches et paiement). Windows/macOS partagent le client `shared/desktop-ui`; Android et Web ont des clients spécifiques. Les contrats Kotlin ne sont pas une implémentation commune à toutes les plateformes.

État de release : **non prêt à déployer**. L’URL Android par défaut pointe vers `.invalid`; aucun `.env` de production ni service d’API configuré n’est fourni dans le dossier. OpenAI et SasPay ne peuvent donc pas être déclarés connectés. SQLite reste le stockage de prototype. Les installateurs desktop signés ne sont pas présents. Le projet n’a pas de dépôt Git (`git rev-parse` échoue dans le dossier); les versions ou changements ne peuvent pas être rattachés ici à un commit auditable.

## Résultats observés

| Surface | Ce qui est vérifié localement | Limites empêchant la déclaration « fonctionnel/production » |
|---|---|---|
| Android | Sources Kotlin, APK debug préexistant | Build courant échoue à `processDebugResources` : AAPT2 Linux x86 ne démarre pas sur Termux ARM64; aucun test d’installation/parcours sur appareil; URL serveur non configurée |
| Windows | `:windows:build` Gradle réussi; JAR et distributions générés; smoke checks Java partagés réussis | L’application n’a pas été lancée sur Windows; pas d’installateur/signature; tâches Gradle de tests marquées `NO-SOURCE` |
| macOS | `:macos:build` Gradle réussi; JAR et distributions générés; smoke checks Java partagés réussis | Pas de test sur macOS; pas d’APP/DMG signée/notarisée; tâches Gradle de tests `NO-SOURCE` |
| Web | 3 contrôles statiques de routes/liens/responsive réussis; fichiers JavaScript passent `node --check` | Aucun navigateur/serveur configuré pour un test de parcours; proxy API absent/non vérifié; XSS/CSP et stockage session à valider |
| Backend | Routes et protections présentes dans les sources; corrections CORS avec test de régression ajouté | Aucun backend de préproduction/production testé; pytest/FastAPI ne sont pas installables proprement sous le Python 3.14 Android de cet environnement (pydantic-core tente une compilation locale; Playwright n’a pas de distribution compatible); SQLite de prototype |
| OpenAI | Une intégration serveur est présente et aucune valeur de clé trouvée dans les sources texte | Aucune clé/configuration ni appel réel vérifié; santé `unconfigured` si clé absente |
| Mémoire | CRUD utilisateur et récupération de contexte présents côté serveur | Synchronisation réelle non testée entre comptes/clients; vérification multi-compte requise |
| SasPay | Adaptateur, webhook signé, idempotence et vérification serveur codés | Credentials marchand et webhook absents; aucun paiement sandbox effectué; configuration/test externe requis |
| Automatisations | Endpoints et journaux serveur; Android scheduler/worker local pour rappels | Backend n’est pas un ordonnanceur autonome général; interface Android de gestion absente; clients desktop sans scheduler persistant; états/exécutions inter-plateformes non testés |
| Web Agent | Playwright côté serveur, sessions et confirmations implémentés | Nécessite OpenAI, Playwright/Chromium, ressources serveur et compte Pro; aucune mission réelle testée |
| Site officiel | Routes locales et contrôle statique de liens définis | Aucun domaine/hébergement vérifié; aucun paquet public à télécharger; certains textes marketing/docs doivent rester cohérents avec le statut prototype |

## Parité constatée

- Authentification, conversation, mémoire, quotas et données reposent sur des endpoints communs, mais le comportement UI et la persistance de session varient : Android chiffre via Keystore; desktop garde en mémoire; Web utilise `sessionStorage`.
- Android offre la voix native; les clients desktop et Web n’ont pas une expérience voix équivalente.
- Les parcours profil, sélection/suppression d’historique, paramètres, gestion du compte, automatisations et abonnement diffèrent. La matrice détaillée est dans `feature-parity.md`.
- Le backend applique FREE/PRO et un droit ULTRA/AGENT limité pour automatisations, mais Basic et l’offre Ultra ne forment pas une matrice produit complète. Le checkout SasPay code actuellement l’activation PRO uniquement.
- Les actions système sont nécessairement différentes par OS. Les liens ouverts dans une autre application doivent être présentés comme redirections, pas comme exécutions confirmées.

## Tests et actions locales

- Build desktop : `sh ./gradlew -p apps/desktop :windows:build :macos:build` — réussi. `:desktop-ui:verifyDesktopCore` — réussi. Les tâches de tests classiques desktop n’ont aucune source Java de test détectée par Gradle.
- Modules Kotlin partagés : `:shared:ram-core:domain:test :shared:ram-core:agent:test` — réussi (debug et release).
- Backend : les tests Python ne sont pas exécutables dans ce runtime Android Python 3.14 faute de distributions compatibles pour Pydantic Core/Playwright. Le lancement unittest sans `PYTHONPATH=backend/api` a aussi échoué à l’import; aucun résultat de suite backend n’est revendiqué.
- Après correction d’un test obsolète qui importait les anciennes classes `OpenAIProvider`/`AgentReply`, `PYTHONPATH=backend/api python3 -m unittest discover -s backend/tests -p '*unittest.py' -v` passe : 5 tests (schéma SQLite, scrypt, JWT, allowlist d’actions, refus sans clé OpenAI). Les tests pytest FastAPI (authentification, paiement, automatisations, CORS) restent non exécutés dans cet environnement.
- Web : la suite pytest a été exécutée directement via son contenu avec Python standard — 3 contrôles de routes/liens/ancrages/responsive réussis. `node --check` a réussi pour assistant.js, site.js, auth.js et landing/script.js.
- La déclaration de manifeste vers `AutomationsActivity` sans classe source a été supprimée : aucune référence de navigation vers cette Activity n’a été trouvée, et conserver une Activity fantôme exposait un parcours cassé.
- Le middleware CORS ne permettait initialement que GET/POST; les opérations Web CRUD qui utilisent PUT/PATCH/DELETE auraient échoué en mode API cross-origin. Les verbes requis ont été ajoutés et un test de régression est fourni dans `backend/tests/test_cors.py`.
- Le test `backend/tests/test_openai_provider_unittest.py` pointait vers une API supprimée; il a été remis en cohérence avec `AIProvider` et ses vrais contrats, puis exécuté avec succès.
- Aucun test utilisateur, test e2e, appel OpenAI réel, paiement réel/sandbox ou test d’installation sur OS natif n’a été fait.
- Aucune route de suppression/fermeture de compte n’a été trouvée; le processus actuel pour les demandes de suppression est manuel via le contact de confidentialité. L’identité juridique et le contact de confidentialité du site sont encore signalés comme préparatoires.

## Conditions avant approbation release

Configurer environnement de préproduction; exécuter toutes les suites pytest/Kotlin; tester authentification, cloisonnement, conversations, mémoire, quotas, paiement sandbox, Web Agent, automatisations et suppression de compte; construire/signature/versionner les artefacts depuis une révision Git identifiable; lancer chaque client sur appareil/OS cible; auditer CSP et restaurations de base; puis publier uniquement les builds validés. Voir `deployment.md` et `security.md`.
