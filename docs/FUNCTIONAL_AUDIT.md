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
| FIX-003 | Haute sécurité | Android Accessibilité | Suppression de la capture/cache de texte sur chaque événement d’accessibilité ; lecture conservée uniquement dans l’action ponctuelle confirmée. | Correction source appliquée ; validation sur appareil différée. |
| FIX-004 | Haute sécurité | Backend / espace de travail | Grammaire du terminal lecture seule resserrée : Git limité à commandes exactes, find limité à filtres non-écrivants, chemins relatifs confinés, options de sortie rejetées. | Tests de régression ajoutés ; exécution backend différée au workflow de tests. |
| FIX-005 | Moyenne sécurité | Sous-agents IA | Le contexte non fiable a été déplacé hors des instructions fixes du sous-agent et transmis comme données utilisateur balisées. | Correction source appliquée ; test d’intégration à renforcer. |
| FIX-006 | Haute stabilité | Backend SQLite | Les blocs `with connect()` fermaient auparavant leur transaction mais laissaient la connexion ouverte. Ajout d’une connexion qui se ferme à la sortie du contexte. | Test de régression ajouté ; exécution backend différée au workflow de tests. |
| FIX-007 | Moyenne stabilité | Navigateur agent | À capacité maximale, le gestionnaire pouvait évincer une session d’un autre utilisateur encore active ou en attente de confirmation. Il choisit désormais une session inactive sans confirmation en attente, sinon échoue proprement. | Correction source appliquée ; test de concurrence à ajouter. |
| FIX-008 | Haute intégrité | API tâches | La route de confirmation pouvait réouvrir n’importe quel état terminal. Elle n’autorise désormais que PLANNED et REDIRECTED, afin de préserver la reprise des tâches multi-étapes sans réouvrir les tâches terminées ou annulées. | Test de transitions ajouté ; exécution backend en cours/différée selon le workflow. |
| FIX-009 | Haute sécurité | Authentification / Android | Le coffre Android pouvait conserver un alias Keystore invalide après changement des paramètres de sécurité de l’appareil. La clé est maintenant détectée et renouvelée, ce qui permet une nouvelle connexion après perte de l’ancienne session chiffrée. | Correction source appliquée ; test sur appareil requis. |
| FIX-010 | Haute sécurité | Agent IA | Le contexte mémoire non fiable était placé dans les instructions développeur. Il est maintenant transmis comme donnée utilisateur balisée ; les instructions fixes sont répétées sur chaque continuation Responses avec outils. | Tests de régression ajoutés ; exécution backend différée au workflow. |
| FIX-011 | Haute fonctionnalité | Android, Web, desktop | Les notifications backend n’étaient pas accessibles de manière cohérente depuis les clients. Ajout d’une boîte de réception et d’accusés de lecture ; Web/desktop actualisent la page ouverte et Android utilise WorkManager pour une vérification périodique. | Code et tests statiques présents ; essais réels et permissions à vérifier. |
| FIX-012 | Haute fonctionnalité | Android, Web, desktop | Les clients n’offraient pas un parcours complet de création/gestion des rappels planifiés. Ajout de formulaires et commandes de pause/reprise/suppression ; Android propose les rappels quotidiens, Web/desktop couvrent ONCE/DELAY/DAILY/WEEKLY/MONTHLY. | Code source ajouté ; vérification backend et comportement réel différés. |
| FIX-013 | Moyenne observabilité | Backend | Les exceptions du worker d’automatisation étaient silencieusement ignorées. Elles sont maintenant consignées avec leur trace dans les logs du serveur ; le cycle de vie FastAPI utilise un lifespan pour démarrer/arrêter proprement le worker et le navigateur. | Correction source appliquée ; vérifier les logs sur l’environnement déployé. |

## Corrections supplémentaires

| ID | Priorité | Élément | Correction | Validation |
|---|---|---|---|---|
| FIX-031 | Haute fonctionnalité / sécurité | Authentification Web | Ajout des connexions Google, GitHub et Apple, comptes OAuth liés à l’adresse e-mail vérifiée, codes d’échange à usage unique, stockage des identités et tests dédiés. | Code et tests ajoutés ; tests CI et configuration réelle des trois consoles OAuth encore à valider. |
| FIX-032 | Haute fonctionnalité | Site Web / API | Correction de l’URL API par défaut : les pages du site utilisent maintenant les routes FastAPI sur la même origine, sans préfixe `/api`, tout en conservant la possibilité de configurer une origine ou un proxy différent. | Source et contrôles statiques CI ajoutés ; vérification sur le déploiement Render à effectuer. |

## Défauts fonctionnels confirmés à corriger

| ID | Priorité | Plateformes | Constat vérifié | Suite prévue |
|---|---|---|---|---|
| UI-001 | Corrigé source | Windows, macOS, Linux | La navigation desktop n’affichait auparavant qu’un message de statut. | Vues de consultation Historique, Tâches, Automatisations, Profil et Abonnement ajoutées ; écrans Mémoires (ajout/modification/suppression), Vision (avec consentement), Web Agent et Paramètres ajoutés. Validation d’exécution différée. |
| VOICE-001 | Corrigé source partiel | Web | L’interface Web ne proposait que le texte. | Ajout d’une dictée via Web Speech API, d’une demande de consentement au microphone et d’une lecture vocale activable. Le navigateur doit prendre en charge SpeechRecognition pour la dictée ; le mode texte reste disponible. Validation navigateur différée. |
| VOICE-002 | Corrigé source partiel | Windows, macOS, Linux | Le client desktop ne proposait pas de capture micro ni de lecture vocale. | Ajout Java Sound, WAV vers l’API de transcription et TTS local via System.Speech/say/espeak ; validation matérielle et compilation encore différées. |
| ACTION-001 | Revue requise | Windows, macOS, Linux | Le client journalise les ouvertures et transferts vers des applications/systèmes comme `REDIRECTED`. Ce statut peut être plus honnête qu’un succès vérifié lorsque le client ne peut pas observer l’action finale. | Conserver ce statut pour les transferts non vérifiables ; vérifier séparément les actions réellement exécutées localement et les échecs. |
| UI-002 | Moyenne | Android, Web, desktop | Certaines pages existent côté API mais leur couverture d’interface diffère entre clients. La présence d’une route ou d’un bouton n’est pas une preuve de fonctionnalité complète. | Construire une matrice page × opération × plateforme, puis tester chaque parcours réel. |

## Points de risque à approfondir — pas encore déclarés comme bugs confirmés

- **Sécurité et données** : SQLite et les mémoires/conversations sont stockés sur le serveur sans chiffrement applicatif général au repos. Vérifier le chiffrement du volume, les sauvegardes, les accès opérateur, la suppression des comptes et la durée de conservation avant production.
- **Navigateur agent / DNS** : le contrôle HTTPS vérifie les adresses DNS avant la navigation, mais une fenêtre de DNS rebinding entre validation et connexion reste un risque d’infrastructure. Prévoir un egress proxy ou une politique réseau qui bloque les plages privées au niveau du conteneur.
- **Isolation multi-utilisateur** : vérifier chaque route qui lit ou modifie des conversations, fichiers, tâches, notifications, automatisations, sessions et connexions externes avec deux comptes distincts.
- **Automatisations** : le worker serveur ne traite actuellement que `notification.remind`; les déclencheurs événementiels et conditions sont explicitement refusés. Les clients proposent désormais des rappels planifiés, pas un moteur d’automatisation universel.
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

Les corrections FIX-001 à FIX-019 sont des modifications de code, pas une validation de build ou de fonctionnement matériel. Aucun statut « fonctionne sur appareil » ou « fonctionne sur tous les OS » ne sera attribué avant les essais réels correspondants.


## Vérifications effectuées sans compilation de plateforme

- Dernier commit de code audité : `dea9e417d4cf771c09e6d173c6e4833c7d7f643c` ; dernier commit documentaire : `84992c5ab7f822a40407bc08646618e25dc1d5a4`.
- CI sur le commit de code : **48 tests backend réussis**, 1 avertissement Starlette/httpx ; contrôle syntaxique JavaScript Web réussi. Aucun échec.
- Compilations Android, Windows, macOS et Linux : **ignorées volontairement** pendant l’audit fonctionnel ; aucune validation de binaire ou d’appareil n’est revendiquée.
- Web static check : **réussi** (`node --check website/assistant/assistant.js`).
- Android, Windows, macOS et Linux : jobs de compilation **ignorés volontairement** tant que l’audit fonctionnel n’est pas terminé.
- Vérification syntaxique JavaScript Web : **réussie** avec `node --check`.
- Jobs Android, Windows, macOS et Linux : **ignorés volontairement** tant que `RAMIA_PLATFORM_BUILDS_ENABLED` n’est pas activé.
- Les deux anciens bloqueurs de compilation (métadonnées Kotlin et syntaxe Java) ont reçu une correction source, mais ils ne sont pas encore déclarés résolus par compilation.
- Les nouveaux parcours Android/desktop (Compose, Java Swing, WorkManager, permissions, audio, actions système) nécessitent encore une vérification sur leurs plateformes réelles.

## Corrections source supplémentaires

| ID | Priorité | Plateformes | Correction et portée | État |
|---|---|---|---|---|
| FIX-014 | Haute fonctionnalité | Windows, macOS, Linux | Les clients desktop n’avaient pas de dictée ni de lecture vocale. Ajout d’une capture microphone explicite, d’un WAV PCM transmis à l’API de transcription et d’une lecture locale via System.Speech, say ou espeak/speech-dispatcher. | Code ajouté ; compatibilité micro/voix à vérifier sur chaque OS réel. |
| FIX-015 | Haute fonctionnalité | Desktop | Les tours desktop n’envoyaient pas `conversation_id` au backend ; chaque message risquait donc de créer une conversation séparée. Le client transmet maintenant l’identifiant, préserve le transcript lors de la navigation et permet de démarrer/reprendre une conversation. | Correction source appliquée ; validation UI desktop différée à la compilation et au test réel. |
| FIX-016 | Haute expérience utilisateur | Android, Windows, macOS, Linux, Web | L’écran principal n’avait pas une composition visuelle cohérente. Le grand orbe bleu électrique, l’anneau cyan, le cœur bleu-noir lumineux, l’onde animée et le message d’accueil sont maintenant reproduits dans JarvisOrb Android, le composant Swing partagé et le Web ; les états écoute/réflexion/parole animent l’orbe lorsque disponibles. | Sources harmonisées ; captures comparatives et validation visuelle sur appareils réels encore nécessaires. |
| FIX-017 | Haute sécurité | Windows, macOS, Linux | Le validateur desktop annonçait accepter uniquement des URL HTTPS publiques, mais ne rejetait pas les hôtes localhost, les IP privées ou les plages réservées. La résolution DNS et les plages locales/réservées sont maintenant contrôlées avant ouverture. | Correction source appliquée ; le risque de rebinding DNS entre vérification et ouverture reste à réduire au niveau réseau. |
| FIX-018 | Haute sécurité | Android | L’action web.open/social.comment.prepare acceptait auparavant toute URL HTTPS avec hôte, y compris une adresse locale ou privée. Le client vérifie maintenant le DNS et refuse les plages privées, locales et réservées avant d’ouvrir le lien. | Correction source appliquée ; risque de rebinding DNS résiduel à traiter au niveau réseau. |
| FIX-019 | Haute fonctionnalité / sécurité | API, Android, desktop, Web | Aucun parcours complet de réinitialisation de mot de passe n’était disponible. Ajout de codes email à usage unique, hachés et expirant après 15 minutes, limitation des demandes, réponse anti-énumération et révocation de toutes les sessions après changement. Formulaires ajoutés sur Web, Android et desktop. | Tests backend ajoutés ; vérifier SMTP et les trois parcours clients sur appareils réels. |

| FIX-020 | Haute fiabilité financière | API SasPay | Un timeout après création fournisseur pouvait laisser un paiement local PENDING sans référence fournisseur, puis bloquer toute nouvelle tentative. La réponse expose maintenant retry_required et une route relance avec la même clé d’idempotence ; pays/opérateur et empreinte HMAC du numéro empêchent une relance avec un autre moyen de paiement ; le statut SUCCESS n’est renvoyé qu’après vérification serveur. | Tests de timeout/retry et de statut fournisseur ajoutés ; sandbox SasPay réelle encore requise. |

| FIX-021 | Haute fonctionnalité | Android, Windows, macOS, Linux, Web | Le checkout PRO n’était pas exploitable de façon homogène et un paiement en attente sans réponse pouvait rester invisible après redémarrage. Les clients affichent maintenant les options réseau SasPay, restaurent le moyen de paiement et l’opérateur d’origine, créent ou relancent le même paiement avec le même numéro, récupèrent le paiement en attente côté serveur, vérifient son statut et ouvrent uniquement un domaine SasPay HTTPS autorisé. Le retour Web pointe vers une vraie page assistant. | Code ajouté ; essais sandbox et retours réels sur chaque client encore requis. |

| FIX-022 | Haute accessibilité vocale | Web | Les navigateurs sans SpeechRecognition n’avaient aucun moyen de dicter. Ajout d’un enregistrement MediaRecorder avec consentement, conversion locale PCM WAV 16 kHz, envoi multipart à l’API de transcription et possibilité de relire avant envoi. | Code ajouté ; essais sur Chrome, Firefox et Safari réels encore requis. |

| FIX-023 | Haute sécurité | Web | L’action web.open affichait une confirmation générique sans révéler la destination et ne vérifiait pas les résolutions DNS privées. L’URL exacte est maintenant affichée et une validation backend réutilise la garde HTTPS publique avant l’ouverture. | Tests de garde ajoutés ; le navigateur résout de nouveau le DNS à l’ouverture, donc un faible risque de rebinding subsiste. |

| FIX-024 | Haute fiabilité / anti-abus | API Web et paiements | Le compteur commun ne comptait que les échecs, alors que les nouvelles routes enregistraient toutes les demandes comme échecs. Le mécanisme dédié compte désormais toutes les requêtes de validation URL, création, statut et relance de paiement, avec limites séparées par compte. | Test de limite ajouté ; 46 tests backend et contrôle syntaxique Web réussis. |
| FIX-025 | Haute intégrité financière | Android | Le chargement asynchrone du catalogue Mobile Money pouvait écraser le pays/opérateur restauré depuis un paiement en attente. La sélection en cours est maintenant préservée et l’opérateur est réinjecté temporairement s’il manque au catalogue. | Correction source et test backend non concerné ; compilation et essai Android différés. |

| FIX-026 | Haute sécurité | Android WebView | Le navigateur intégré n’acceptait que le schéma HTTPS, sans vérifier la résolution DNS des liens, de la navigation initiale ni des ressources distantes. Ajout d’une politique commune HTTPS/DNS public, validation asynchrone des navigations et blocage des ressources vers des hôtes privés ou locaux. | Correction source appliquée ; essais sur appareils et tests de navigation WebView différés jusqu’à la phase de validation plateforme. |
| FIX-027 | Haute confidentialité | Web | Lors d’un changement de page pendant une capture, le flux micro pouvait rester actif jusqu’à la fin de la transcription. Les pistes audio sont maintenant arrêtées immédiatement, la requête de transcription est annulée et une permission accordée après navigation n’ouvre pas une capture sur une page quittée. | Contrôle syntaxique Web et tests de workflow à confirmer sur le dernier commit. |

| FIX-028 | Haute stabilité Android | Module executor | Le module Android executor utilisait les coroutines sans déclarer sa propre dépendance, ce qui pouvait échouer lors de la compilation indépendante du module. Déclaration explicite de `kotlinx-coroutines-android` et de JUnit pour les tests de politique URL. | Configuration source corrigée ; compilations et tests Kotlin toujours différés. |
| FIX-029 | Haute fiabilité Web | Web | La page assistant pouvait démarrer le polling des notifications après qu’une session expirée avait déjà été effacée. Le démarrage du polling vérifie maintenant qu’un jeton d’accès existe toujours. | Contrôle JavaScript statique du dernier commit à confirmer. |

| FIX-030 | Haute fiabilité | Automatisations backend | Mettre en pause ou désactiver un rappel pouvait libérer le verrou `is_running` sans annuler son exécution en cours ; le contrôle de limite active n’était pas sérialisé avec les autres mises à jour. La transition utilise maintenant `BEGIN IMMEDIATE`, annule les exécutions encore RUNNING et borne la mise à jour au propriétaire. | Tests de pause/annulation et d’isolation inter-comptes ajoutés ; CI réussie (48 tests backend). |
