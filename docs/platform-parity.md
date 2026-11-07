# État de parité par plateforme

Référence de comparaison : client Android (sources présentes). Revue initiale : 2026-10-07; audit de suivi : 2026-10-08. Les statuts indiquent ce que le dépôt contient aujourd’hui, non une cible théorique. Les builds desktop compilent les JAR/distributions, mais cela ne prouve ni l’exécution sur Windows/macOS, ni la parité produit, ni la disponibilité d’installateurs signés.

- `[✓]` Disponible : fonctionnalité vérifiée dans la plateforme concernée.
- `[~]` Disponible avec adaptation : équivalent identifié ou service partagé présent, adaptation/connexion UI reste à faire.
- `[!]` Limitation de plateforme : capacité non équivalente ou limitée par le système/navigateur.
- `[ ]` À implémenter : aucun client ou adaptateur correspondant n’a été trouvé.

| Domaine / fonctionnalité de référence Android | Android | Windows | macOS | Web |
|---|---:|---:|---:|---:|
| Client applicatif RAM IA et identité | [✓] | [~] Client desktop Java créé | [~] Client desktop Java créé | [~] Client Web `website/assistant/`; site public séparé |
| UI assistant, navigation et états | [✓] | [~] UI partagée initiale | [~] UI partagée initiale | [~] navigation responsive et vues applicatives, orb/voix à compléter |
| Conversations synchronisées backend | [~] listes et messages backend; Android utilise la conversation récente | [~] appels API actifs; sélection explicite à finir | [~] appels API actifs; sélection explicite à finir | [~] historique sélectionnable et reprise de chat via `conversation_id` |
| Texte, agent et orchestration OpenAI côté backend | [~] client Android connecté | [~] chat connecté à `/agent/turn` | [~] chat connecté à `/agent/turn` | [~] pages non connectées |
| Historique/contexte conversationnel | [~] contexte backend; liste sans ouverture du détail | [~] détail conversations API; sélection explicite à finir | [~] détail conversations API; sélection explicite à finir | [~] liste, détail, sélection et création; conversation conservée au backend |
| Mémoire utilisateur CRUD | [~] écran/endpoint, mutations Pro | [~] CRUD API connecté | [~] CRUD API connecté | [ ] |
| Compte, vérification email et session persistante | [✓] UI, refresh et Keystore | [~] inscription/login/refresh; token mémoire | [~] inscription/login/refresh; token mémoire | [~] login/refresh dans l’app, inscription/vérification via le site public, tokens `sessionStorage` |
| Quota et abonnement | [~] FREE/PRO côté backend; UI abonnement | [~] usage/statut API | [~] usage/statut API | [ ] |
| Basic et Ultra/Agent | [!] non complets côté backend | [!] | [!] | [!] |
| SasPay, activation confirmée serveur | [~] Checkout, vérification serveur et webhook signés présents; aucun sandbox réel testé | [!] | [!] | [!] |
| Capture micro et reconnaissance vocale | [✓] capture PCM puis endpoint | [ ] non implémenté dans le client desktop | [ ] non implémenté dans le client desktop | [ ] capture et transcription non implémentées dans le client |
| Synthèse et lecture vocale | [✓] endpoint + MediaPlayer | [ ] non implémenté | [ ] non implémenté | [ ] endpoint non raccordé au client |
| Interruption vocale/barge-in | [✓] capture concurrente/annulation Android | [ ] | [ ] | [!] à concevoir avec API audio navigateur; non disponible actuellement |
| Recherche Web avec citations | [~] agent backend | [~] backend partagé; UI à faire | [~] backend partagé; UI à faire | [~] backend partagé; UI à faire |
| Web Agent distant Playwright | [~] missions/confirmations dans l’app | [~] mission + dialogue de confirmation | [~] mission + dialogue de confirmation | [~] service partagé, UI à faire |
| Navigation Web manuelle | [✓] WebView Android | [~] WebView/ navigateur système à décider | [~] WebKit/navigateur système à décider | [✓] navigateur courant |
| Plans et confirmations d’actions | [✓] plan backend, dialogue, exécuteur Android | [~] confirmation et action allowlistée; action journalisée | [~] confirmation et action allowlistée; action journalisée | [~] actions autorisées limitées au Web |
| Actions application locale | [~] applications ciblées/Intents, résultat parfois redirection | [~] URI connues + fallback Web, confirmation et journal | [~] Launch Services allowlist + fallback Web, confirmation et journal | [!] pas de lancement arbitraire d’app locale |
| Appels et messagerie | [~] composeur/WhatsApp prérempli; utilisateur termine | [~] tel: via handler OS; WhatsApp Web | [~] tel: via handler OS; WhatsApp Web | [!] liens vers services, aucune action locale générale |
| Brouillons réseaux sociaux | [~] intents; publication manuelle | [~] partage/lien application à faire | [~] partage/lien application à faire | [~] navigation vers service, pas d’API publish |
| Réglages système | [~] ouverture réglages Android sans modification | [~] liens `ms-settings:` allowlistés | [~] ouverture générale System Settings seulement | [!] interdit par le navigateur |
| Lecture ponctuelle d’écran | [~] AccessibilityService opt-in en lecture seule | [!] permission/API à étudier et limiter | [!] autorisation Accessibility dédiée, audit nécessaire | [!] page RAM seulement, pas écran global |
| Vision image | [~] sélecteur, consentement et validation; fournisseur indisponible | [~] sélecteur, consentement, validation; fournisseur absent | [~] sélecteur, consentement, validation; fournisseur absent | [~] input fichier; fournisseur partagé |
| Automatisations et rappels | [~] modèles Room, scheduler et worker pour `notification.remind`; aucune UI de création/gestion; manifeste référence une `AutomationsActivity` introuvable | [ ] UI, scheduler persistant et adaptateur à faire | [ ] UI, scheduler persistant et adaptateur à faire | [~] liste backend en lecture; pas d’éditeur; tâche serveur possible sans onglet, pas de garantie d’exécution navigateur |
| Notifications | [~] permission Android 13+ et worker | [~] API notifications natives à faire | [~] notifications natives à faire | [~] permission et contexte navigateur requis |
| Tâches, runs et journaux synchronisés | [~] création et journaux par l’assistant; écran tâches en lecture seule | [~] liste API en lecture; détail et journaux à faire | [~] liste API en lecture; détail et journaux à faire | [~] liste API en lecture; détails/logs absents |
| Capacités déclarées réellement disponibles | [~] registry Android affiché | [ ] | [ ] | [ ] |
| Liens de téléchargement publiés | [~] APK non vérifié ici | [~] app Gradle; MSI/EXE non générés | [~] app Gradle; APP/DMG non générés | [~] page à vérifier/configurer |

## Conditions de fermeture de parité

Une ligne ne passe à `[✓]` qu’après implémentation et vérification sur la plateforme visée, y compris ses erreurs, permissions, confirmations et limites. Chaque capacité locale doit fournir sa disponibilité réelle au registre partagé. Les résultats d’actions doivent distinguer réussite, échec et redirection vers l’utilisateur. Les fonctions serveur (identité, compte, conversation, mémoire, contexte, quota et permissions de plan) doivent garder une source canonique unique. Le relevé écran par écran et l’inventaire des contrôles Android sont documentés dans [`feature-parity.md`](feature-parity.md).

Windows/macOS disposent d’un client Java desktop partagé; Android et Web ont leurs clients dédiés. Les détails fonctionnels ci-dessus restent à traiter comme inventaire du code, pas comme vérification de tous les parcours. Le contrôle précis est dans [`feature-parity.md`](feature-parity.md). Au 2026-10-08, un build Android a été lancé dans Termux ARM; le résultat est consigné dans le rapport d’audit. Aucun test sur appareil Windows, macOS ou Android n’a été effectué. La déclaration Android orpheline `AutomationsActivity` a été retirée du manifeste; l’UI de gestion des automatisations reste à construire.
