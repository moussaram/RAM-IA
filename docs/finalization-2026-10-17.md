# Finalisation RAM IA — 17 octobre 2026

## État général

Le dépôt possède une révision Git (`main`, commit `5246002`) et l’arbre de travail était propre à l’inspection. La revue confirme que le rapport du 8 octobre est partiellement dépassé : le checkout SasPay, la vérification serveur, le webhook signé et l’idempotence sont maintenant présents dans `backend/api/ramia/main.py`. Cette intégration n’a pas été testée avec le service sandbox ni avec des identifiants marchand. Aucun secret ou environnement de production n’a été fourni.

Aucun déploiement, publication, paiement réel, appel OpenAI réel, test de navigateur, ni test sur appareil/OS natif n’a été réalisé. L’application ne peut pas être qualifiée de prête à publier. SQLite, les identifiants fournisseur, SMTP, TLS et les domaines restent des dépendances de déploiement.

## Vérifications exécutées ici

- `sh ./gradlew -p apps/desktop :windows:build :macos:build :desktop-ui:verifyDesktopCore` : succès. Les tâches `windows:test` et `macos:test` sont `NO-SOURCE`; `verifyDesktopCore` passe.
- `sh ./gradlew :shared:ram-core:domain:test :shared:ram-core:agent:test` : succès; tâches debug/release Kotlin exécutées ou à jour.
- `PYTHONPATH=backend/api python3 -m unittest discover -s backend/tests -p '*unittest.py' -v` : 5 tests réussis (SQLite, scrypt, JWT, allowlist d’actions, refus sans clé OpenAI).
- `python3 -m pytest backend/tests -q` : non exécuté, `pytest` absent (`No module named pytest`). Les suites FastAPI ne sont donc pas vérifiées.
- Trois fonctions de contrôle de `website/tests/test_routes.py`, exécutées directement avec Python standard : succès (routes/pages, liens/ancrages, responsive/formulaires).
- `node --check` sur `assistant.js`, `site.js`, `auth.js` et `landing/script.js` : succès.
- `sh ./gradlew assembleDebug` : échec à `:app:processDebugResources`; AAPT2 fourni pour Linux x86 démarre avec `Syntax error` sur Termux ARM64. Aucun nouvel APK n’a été produit.
- Aucun test d’installation sur Android, Windows ou macOS. Aucun test browser E2E.

## Matrice de release

| Plateforme | État du code | Compilation | Tests exécutés | Fonctions visibles dans le code | Blocages / avant publication |
|---|---|---|---|---|---|
| Android | Client Kotlin/Compose, API, Keystore, audio et actions Android présents | APK debug bloqué par AAPT2 Linux x86 sur ARM64; AAB non produit | Modules Kotlin partagés passent; aucune installation/parcours appareil | Conversation, compte, mémoire, voix et intentions natives selon les sources | Builder Linux x86/CI ou hôte compatible, backend HTTPS, test sur appareils/API visés, signature et vérification release |
| Windows | Client Java partagé présent | `:windows:build` réussi; distribution Gradle locale | Smoke check partagé réussi; `windows:test` `NO-SOURCE`; pas de test Windows natif | Texte, historique, tâches, mémoire, compte, abonnement et Web Agent distant selon UI/API | Installer EXE/MSI et signature sur Windows; test natif; persistance session, voix et automatisations desktop manquantes |
| macOS | Client Java partagé présent | `:macos:build` réussi; distribution Gradle locale | Smoke check partagé réussi; `macos:test` `NO-SOURCE`; pas de test macOS natif | Mêmes parcours desktop; actions système macOS limitées | APP/DMG, signature/notarisation et test sur Mac; voix et automatisations persistantes manquantes |
| Web | Client assistant et site statiques présents | Contrôles JS/statique réussis; aucun bundle de production/deploy exécuté | 3 tests statiques de route/liens/formulaires + 4 `node --check` réussis | Compte, assistant texte, historique, mémoire, Web Agent selon raccords API | API HTTPS/proxy et CORS, navigateur E2E, audit CSP/session; voix et entitlements incomplets; aucune mise en ligne |
| Backend | FastAPI, auth, conversations, quotas, OpenAI, mémoire, agent et SasPay dans le code | Aucun build backend requis exécuté | 5 tests unittest réussis | Intégrations conditionnelles à secrets/config; paiement activé exclusivement par vérification serveur | pytest absent; staging et secrets absents; OpenAI/SasPay/SMTP non testés; remplacer SQLite de prototype par stockage de production, sauvegardes et contrôle multi-compte |

## Éléments restant à compléter

1. Installer les dépendances de test compatibles et exécuter toute la suite pytest/FastAPI en CI Linux pris en charge.
2. Configurer une préproduction HTTPS, OpenAI, SMTP et SasPay; valider scénarios d’échec, webhooks, idempotence, remboursements/expiration selon contrat, et cloisonnement multi-compte.
3. Fournir une fermeture/suppression de compte conforme au parcours de confidentialité et vérifier l’effacement des données liées.
4. Terminer la parité UI voix, automatisations, choix/gestion d’abonnement et historique sur desktop/Web; vérifier les permissions et résultats d’actions réels.
5. Construire l’APK/AAB dans un environnement Android compatible, puis EXE/MSI sur Windows et APP/DMG signées/notarisées sur macOS.
6. Tester chaque artefact sur sa plateforme; configurer téléchargements uniquement après publication réelle des fichiers et ne déployer le site qu’après validation du proxy/API et autorisation de publication.
7. Revoir tarifs Basic/Pro/Ultra avec le modèle d’entitlements réellement supporté par le backend. Les paiements ne doivent pas être présentés comme disponibles avant alignement de ces plans et prix.
