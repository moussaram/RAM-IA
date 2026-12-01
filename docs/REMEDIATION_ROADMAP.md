# Plan de remédiation RAM IA

> Branche de travail : `fix/ramia-hardening-phase-1`  
> Base technique : `feat/hermes-agent-runtime`  
> Règle : aucune modification directe de `main`, aucune fusion automatique et aucun déploiement de production pendant les corrections.

Ce document suit l'état réel du travail. « Présent dans le code » ne signifie pas « validé en production ».

## Phase 1 — Sécurité et fiabilité du backend

| Sujet | État | Critère de sortie |
|---|---|---|
| Syntaxe des schémas OAuth | Corrigé sur la branche | Import Python et collecte de tous les tests réussis |
| Contexte des Skills | Corrigé : sérialisation JSON bornée, marquage explicite comme procédure non fiable | Tests anti-injection et isolation par compte réussis |
| Taille des réponses fournisseur | Corrigé : lecture plafonnée à 16 Mio | Test de dépassement réussi |
| Registre central des outils | À compléter | Tous les outils serveur déclarés dans un registre unique avec schéma, permissions, risque, plateforme et confirmation |
| Validation des sorties d'outils | À renforcer | Arguments inconnus/rejetés, sortie bornée, erreurs sans fuite de secrets |
| Mémoire et suppression | À renforcer | Isolation par utilisateur, export/suppression vérifiés, tests de régression |
| Automatisations | À renforcer | Reprise après redémarrage, absence de doublons, gestion des fuseaux horaires/DST, journalisation et limites |
| MCP | Partiel | Transport pris en charge clairement documenté, consentement par compte, confirmation et intégration au moteur d'agent |
| Sandbox distant | Désactivé tant que l'hôte HTTPS et le secret HMAC ne sont pas configurés | Tests d'intégration sur hôte jetable, isolation réseau/FS/ressources, échec fermé |
| Fournisseurs IA | OpenAI uniquement | Interface fournisseur, gestion des capacités, erreurs, délais, quotas et tests par adaptateur |

## Phase 2 — Client Android et actions

1. Unifier le chemin de démarrage entre `JarvisActivity` et `MainActivity`.
2. Faire passer capture audio, transcription, synthèse vocale, interruption (barge-in), conversation et exécution d'actions par un seul orchestrateur.
3. Centraliser les permissions et confirmations dans un contrat commun.
4. Afficher un résultat d'action uniquement après retour vérifié de l'exécuteur.
5. Ajouter tests unitaires/instrumentés pour refus, annulation, erreurs, interruptions audio et reprise après rotation/recréation d'activité.

Critère de sortie : un seul parcours principal testé sur un appareil Android réel, sans double exécution ni succès annoncé prématurément.

## Phase 3 — Agent, Skills et sous-agents

1. Unifier les outils natifs, workspace, navigateur, MCP et connecteurs dans le registre.
2. Ajouter métadonnées : identifiant stable, schéma strict, description, permission, niveau de risque, plateformes et politique de confirmation.
3. Limiter chaque exécution par nombre d'appels, durée, taille d'entrée/sortie et budget fournisseur.
4. Encadrer toutes les données externes (pages, fichiers, mémoire, Skills et sous-agents) comme données non fiables.
5. Ajouter tests d'injection de prompt, appels multiples, limites et outils inconnus.

Critère de sortie : chaque appel est traçable, autorisé, borné et vérifiable.

## Phase 4 — Automatisations et connecteurs

1. Conserver le rappel comme action serveur autorisée jusqu'à la mise en place d'un moteur d'exécution sûr.
2. Séparer le worker de l'API avant tout déploiement multi-réplicas.
3. Migrer vers PostgreSQL avec migrations versionnées et verrouillage transactionnel avant concurrence multi-instance.
4. Ajouter reprises idempotentes, délais exponentiels, dead-letter et observabilité.
5. Étendre les messageries uniquement après définition du consentement, de la persistance, de la suppression et de la confirmation utilisateur.

Critère de sortie : aucun rappel dupliqué, aucune action non autorisée et comportement documenté si le serveur est arrêté.

## Phase 5 — Multiplateforme et qualité de livraison

1. Réactiver les builds Android, Windows, macOS et Linux dans GitHub Actions après vérification des commandes et dépendances.
2. Ajouter build Web, tests de contrat API et analyse statique.
3. Tester les parcours critiques sur appareils/systèmes réels.
4. Signer les artefacts, publier les sommes SHA-256 et vérifier les releases.
5. Documenter les capacités réellement disponibles par plateforme ; masquer les commandes non prises en charge.

Critère de sortie : build reproductible pour chaque cible, tests verts et matrice de capacités exacte.

## Phase 6 — Mise en production

- Ne pas activer la sandbox sans hôte isolé dédié, HTTPS et secret HMAC fort.
- Ne pas passer à plusieurs workers avec SQLite et scheduler intégré.
- Ne pas annoncer de parité native avant tests réels.
- Préparer sauvegarde/restauration, migrations, supervision, alertes, rotation des secrets et procédure de retour arrière.
- Faire une revue de sécurité et une validation fonctionnelle avant toute fusion vers `main`.

## Journal des interventions

### 2026-12-01 — Phase 1, première passe

- Corrigé une déclaration `OAuthExchangeIn` qui contenait des séquences `\\n` littérales et bloquait l'import de `schemas.py`.
- Remplacé l'assemblage pseudo-XML des Skills par une sérialisation JSON compacte et bornée.
- Ajouté un test vérifiant qu'un contenu de Skill ne peut pas falsifier des balises de contexte.
- Ajouté une limite de 16 Mio à la lecture des réponses fournisseur.
- Ajouté un test vérifiant que la réponse est lue avec une taille maximale.
- Mis à jour le test d'isolation des Skills pour attendre le tableau JSON vide `[]`.
- Activé le workflow backend sur les branches `fix/**`.
- CI : la première exécution a révélé le défaut OAuth; la suivante a révélé une assertion de test obsolète après le passage au JSON. La validation du commit courant reste en attente.

