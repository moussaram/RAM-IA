# RAM IA — registre d’audit fonctionnel

Dernière mise à jour : 2026-12-01  
Branche de travail : `feat/hermes-agent-runtime`  
Règle de conduite : aucune nouvelle compilation de plateforme avant la clôture de l’audit fonctionnel et des corrections de code.

## Corrections appliquées sur la branche

| ID | Priorité | Élément | Correction | Validation |
|---|---|---|---|---|
| FIX-001 | Bloquant | `shared/desktop-ui/.../RamDesktopMain.java` | Parenthèse manquante dans la création du `BasicStroke` de l’onde Jarvis. | Correction source appliquée ; compilation différée. |
| FIX-002 | Bloquant | `build.gradle.kts`, `apps/android/build.gradle.kts` | Kotlin 1.9.x ne pouvait pas lire les métadonnées Kotlin 2.1.0 des dépendances Android. Passage à Kotlin 2.1.20 et au plugin Compose Kotlin, suppression de l’ancien `composeOptions`. | Configuration source mise à jour ; compilation différée. |
| PROCESS-001 | Processus | `.github/workflows/ramia-backend-tests.yml` | Les jobs de compilation Android/Linux sont conditionnés par la variable `RAMIA_PLATFORM_BUILDS_ENABLED == 'true'`. Les tests backend restent actifs. | Vérification du YAML source ; aucun nouveau build de plateforme demandé. |

## Défauts fonctionnels confirmés à corriger

| ID | Priorité | Plateformes | Constat vérifié | Suite prévue |
|---|---|---|---|---|
| UI-001 | Corrigé source | Windows, macOS, Linux | La navigation desktop n’affichait auparavant qu’un message de statut. | Vues de consultation Historique, Tâches, Automatisations, Profil et Abonnement ajoutées ; écrans Mémoires (ajout/modification/suppression), Vision (avec consentement), Web Agent et Paramètres ajoutés. Validation d’exécution différée. |
| VOICE-001 | Corrigé source partiel | Web | L’interface Web ne proposait que le texte. | Ajout d’une dictée via Web Speech API, d’une demande de consentement au microphone et d’une lecture vocale activable. Le navigateur doit prendre en charge SpeechRecognition pour la dictée ; le mode texte reste disponible. Validation navigateur différée. |
| VOICE-002 | Haute | Windows, macOS, Linux | Le client desktop partagé ne présente actuellement aucun contrôle de capture micro ou de lecture vocale. | Définir une interface vocale desktop portable et un adaptateur audio ; ne pas prétendre à la parité tant qu’elle n’est pas testée sur les trois OS. |
| ACTION-001 | Revue requise | Windows, macOS, Linux | Le client journalise les ouvertures et transferts vers des applications/systèmes comme `REDIRECTED`. Ce statut peut être plus honnête qu’un succès vérifié lorsque le client ne peut pas observer l’action finale. | Conserver ce statut pour les transferts non vérifiables ; vérifier séparément les actions réellement exécutées localement et les échecs. |
| UI-002 | Moyenne | Android, Web, desktop | Certaines pages existent côté API mais leur couverture d’interface diffère entre clients. La présence d’une route ou d’un bouton n’est pas une preuve de fonctionnalité complète. | Construire une matrice page × opération × plateforme, puis tester chaque parcours réel. |

## Points de risque à approfondir — pas encore déclarés comme bugs confirmés

- **Sécurité et données** : SQLite et les mémoires/conversations sont stockés sur le serveur sans chiffrement applicatif général au repos. Vérifier le chiffrement du volume, les sauvegardes, les accès opérateur, la suppression des comptes et la durée de conservation avant production.
- **Isolation multi-utilisateur** : vérifier chaque route qui lit ou modifie des conversations, fichiers, tâches, notifications, automatisations, sessions et connexions externes avec deux comptes distincts.
- **Automatisations** : le worker serveur ne traite actuellement que `notification.remind`; les déclencheurs événementiels et conditions sont explicitement refusés. Le décrire comme une capacité limitée, pas comme un moteur d’automatisation universel.
- **Cycle de vie des tâches** : vérifier les transitions confirmée / annulée / en cours / réussie / redirigée / échouée, y compris les tâches à plusieurs étapes et les erreurs partielles.
- **Sessions** : comparer le stockage, le renouvellement, la révocation et la déconnexion des sessions sur Android, Web et desktop.
- **Parité des capacités natives** : distinguer les actions Android, les actions desktop autorisées et les limites incompressibles du navigateur Web. Une même action ne doit jamais être affichée comme disponible si l’adaptateur de la plateforme ne la prend pas en charge.
- **Voix Android** : le parcours Jarvis principal utilise les services Android SpeechRecognizer et TextToSpeech. Vérifier le comportement sans service vocal installé, en cas de refus de permission, d’interruption audio et d’annulation.
- **Configuration de production** : les valeurs par défaut `*.invalid`, l’URL publique locale, les secrets, CORS, SMTP, SasPay et le stockage persistant doivent être validés par environnement avant toute publication.

## Ordre de travail

1. Terminer l’inventaire source et classer chaque point en bug confirmé, lacune fonctionnelle ou risque à vérifier.
2. Corriger les bloqueurs et les parcours communs (authentification, sessions, conversations, actions, tâches).
3. Compléter les fonctions spécifiques de chaque plateforme et documenter les limites honnêtes.
4. Ajouter ou renforcer les tests unitaires et d’intégration sans lancer de compilation de plateforme.
5. Faire une revue de sécurité et des parcours multi-comptes.
6. Seulement après clôture de ces étapes, réactiver les compilations Android, Windows, macOS, Linux et les vérifications Web, puis traiter leurs résultats.
7. Ne pas fusionner la PR ni déployer en production sans instruction explicite.

## Statut de validation

Les corrections FIX-001 et FIX-002 sont des modifications de code, pas des validations de build. Aucun statut « fonctionne sur appareil » ou « fonctionne sur tous les OS » ne sera attribué avant les essais réels correspondants.
