# Architecture RAM IA

## État vérifié au 8 octobre 2026

Le backend FastAPI est la source commune pour les comptes, sessions, conversations, mémoire, agent, tâches, quotas et abonnements. Les clients ne portent pas de cerveau OpenAI séparé : l’appel au fournisseur et les secrets sont côté serveur. Android est un client Kotlin/Compose; le Web est un client JavaScript; Windows et macOS sont deux distributions d’un client Java/Swing partagé dans `shared/desktop-ui` et de l’API commune. `shared/ram-core` partage des contrats et quelques règles Kotlin avec Android, mais n’est pas encore une bibliothèque multiplateforme utilisée par les quatre clients.

Cette architecture est un prototype multi-client, pas un service prêt pour la production. La configuration actuelle est locale (SQLite, URL API Android invalide par défaut, aucun fichier `.env` de production dans le dépôt); aucun serveur externe n’a été interrogé lors de l’audit. Voir [`security.md`](security.md), [`deployment.md`](deployment.md) et [`final-audit-2026-10-08.md`](final-audit-2026-10-08.md) pour les limites et preuves de validation.

```text
apps/android ─┐
apps/windows ─┼── même API HTTPS ── backend/api/ramia (FastAPI)
apps/macos ───┤                    ├─ comptes, sessions, historique, mémoire, quotas
website/assistant ┘                ├─ OpenAI, Web Agent, tâches et automatisations
                                   └─ paiements SasPay (code présent, configuration marchand et validation sandbox requises)

shared/ram-core, shared/api       contrats Kotlin actuels (encore Android/JVM)
shared/desktop-ui                 UI Java/Swing + client HTTPS + adaptateurs desktop
```

## Clients

- Android reste l’application fonctionnelle de référence : Kotlin, Jetpack Compose, Android intents, Room, WorkManager et services Android. Son module `:app` pointe toujours vers `apps/android`; aucune source Android n’a été déplacée pour créer les clients desktop.
- Windows et macOS sont deux applications Gradle distinctes configurées sous `apps/desktop/settings.gradle.kts`. Elles utilisent le même code dans `shared/desktop-ui` et le même backend. Le client Java 17 fournit le chat texte, les comptes, historique, mémoire, tâches, vision consentie et Web Agent. Les adaptateurs `WindowsSystemActions` et `MacOSSystemActions` n’exposent qu’une liste d’actions confirmées. La voix et les automatisations persistantes desktop restent à faire.
- Web est un client distinct sous `website/assistant/`. Il emploie les mêmes routes d’authentification, conversation, mémoire, tâches, abonnement, vision et navigateur; les actions locales du système sont refusées car le Web n’y a pas accès.

## Services partagés

Le backend existant est FastAPI sous `backend/api/ramia/`; plusieurs routes et accès SQLite restent regroupés dans `main.py` et `db.py`. Les dossiers de services documentent la séparation souhaitée : `backend/database`, `openai`, `payments`, `automation` et `web-agent`. La séparation en packages n’est pas encore complète. Tous les clients utilisent les mêmes comptes et données serveur via HTTPS. Le client ne reçoit aucune clé OpenAI ou SasPay.

Le backend détient conversations, messages, mémoires, tâches, logs, abonnements et automations. SQLite est le stockage de développement actuel; prévoir une base de production et des sauvegardes avant service multi-utilisateur. La mémoire est isolée par compte. L’agent utilise le contexte conversationnel et la recherche Web configurée côté serveur. L’agent navigateur utilise Playwright isolé, n’accepte que des URL publiques HTTPS et demande confirmation avant les actions importantes.

SasPay n’est pas une intégration active tant que les endpoints et secrets serveur ne sont pas configurés; le checkout dépend des identifiants et de la disponibilité du service marchand; tester le contrat en sandbox avant production. Vision utilise une interface fournisseur mais reste indisponible sans fournisseur configuré. Les plans Free/Pro existent côté backend; Basic et Ultra/Agent ne forment pas encore un système complet d’entitlements.

## Builds et documentation

- Android : `docs/android.md`
- Windows : `docs/windows.md`
- macOS : `docs/macos.md`
- Comparaison fonctionnelle : `docs/feature-parity.md` et `docs/platform-parity.md`

Les clients desktop compilent via Gradle. `jpackage` prépare MSI/EXE sur Windows et APP/DMG sur macOS; il faut construire, signer et tester les artefacts sur leur système hôte. Aucun artefact desktop signé n’est publié. Le site propose un lien vers le client Web de développement, qui exige un proxy HTTPS `/api` opérationnel avant déploiement.
