# Matrice d’implémentation RAM IA

| Exigence du contexte | État | Limite / prochaine étape |
|---|---|---|
| Kotlin, Compose, modules | Modules `app`, `core:domain`, `agent:engine`, `phone:executor`, `data:network` | SDK 36, target 36 ; APK complet bloqué ici par aapt2 x86 |
| Interface assistant vocal, texte secondaire, quota, profil, navigation | Orb animé à états, contrôle central, commandes vocales auto envoyées et mode texte repliable | Interruption déclenchée par tap ; pas de mot d’activation en arrière-plan |
| Compte, OTP email, sessions persistantes | UI Android + API SMTP/SQLite + refresh token chiffré | Configurer SMTP, domaine et HTTPS de production |
| Conversation/historique persistant | API + écran historique, contexte des 20 derniers tours envoyé à OpenAI | Les conversations utilisent la plus récente par défaut |
| STT/TTS | Capture PCM Android, fin de tour par silence, transcription OpenAI, Responses avec 20 tours de contexte, TTS OpenAI/MP3 ; détection de parole pendant TTS et interruption par voix ou bouton | Annulation d’écho dépend du matériel Android ; URL HTTPS et clé OpenAI de production à configurer |
| Agent/planner structuré | OpenAI Responses, historique de conversation, recherche Web intégrée et appels d’outils à liste fermée ; plans stockés, confirmation et journaux | Les actions appareil sont des propositions ; aucune exécution directe côté serveur |
| Paramètres Android | Intents Wi-Fi, Bluetooth, affichage, son, notifications, localisation, Accessibilité et paramètres généraux | L’utilisateur change le réglage ; RAM ne prétend pas le vérifier |
| Applications et appels | Ouverture d’apps prises en charge ; ouverture du composeur après confirmation | L’utilisateur finit l’action dans Android ; pas d’appel téléphonique direct |
| WhatsApp et réseaux sociaux | Numéro WhatsApp avec brouillon prérempli ; posts préremplis par Intent ; commentaire via page ouverte + presse-papiers | Envoi/publication finale manuelle ; recherche de contact, clics internes et publication API non intégrés |
| Agent Web | Recherche OpenAI ou mission Responses computer pilotant Chromium Playwright isolé par compte, captures d’écran, clics, défilements, saisies et navigation multi-étapes | Sessions en mémoire 30 min, Pro requis, URL publiques HTTPS seulement; confirmation avant contrôles à risque et formulaires; aucun cookie Android ni mot de passe |
| Lecture d’écran | AccessibilityService Android en lecture seule ; activation manuelle ; garde en RAM le dernier écran externe lisible et le supprime après lecture confirmée à OpenAI | Pas de clic UI arbitraire ; contenu visible peut être sensible ; vérifier le comportement sur appareil réel |
| Vision / captures | Sélecteur Android, consentement ponctuel, limite 8 Mo et endpoint Pro | Fournisseur Vision à choisir ; analyse répond explicitement indisponible |
| Mémoire opt-in | CRUD backend et écran de consultation/édition/suppression | Écriture/édition réservées Pro ; historique supprimable |
| Quota Free/Pro | Compté côté serveur, paramétrable par environnement | Valeurs à calibrer ; aucun achat ne peut débloquer Pro actuellement |
| Automatisations P1 — modèle et registre | Modèles Automation/AutomationRun, statuts, déclencheurs, conditions, actions, politique d’échec, schéma structuré et allow-list ToolRegistry avec arguments, risque, permissions et plan minimal | Tests unitaires de validation ajoutés ; aucune action arbitraire ou non inscrite n’est exécutable |
| Automatisations P1 — persistance Android | Room stocke workflows et journaux, filtre par utilisateur, suit l’état de synchronisation et réserve une seule exécution à la fois ; récupération des exécutions interrompues exposée | Synchronisation backend et migration/versionnement des données à compléter |
| Automatisations P2 — compréhension initiale | IntentExtractor sépare conversation, action ponctuelle et mission ; planner local sait préparer un rappel hebdomadaire/quotidien ou différé, et pose une question à la fois si l’heure manque | Aperçu produit désactivé ; autres demandes, notamment les workflows Web multi-étapes, ne sont pas encore planifiables |
| SasPay | Checkout, vérification serveur et webhook signés sont implémentés; tests de fournisseur à compléter | Fournir les identifiants/configuration marchand et valider en sandbox selon le contrat SasPay du compte |
| Réseaux sociaux | Préparation de brouillons via les intents Android | Publication/commentaire direct via API indisponible sans OAuth/accès officiel de chaque plateforme |
| Accessibility | Lecture ponctuelle et manuelle activable dans Android | Aucun pilotage général d’écran ; permission et comportement à valider sur chaque appareil |
| Logs d’agent | Tâches et action_logs serveur, états distincts | Les actions sont exécutées localement ; journal reçu de l’application |
| Tests | 3 tests backend stdlib et 6 tests Kotlin agent exécutés avec succès | pytest absent ; APK complet bloqué par `aapt2` x86 sur ARM ; E2E téléphone non fait |
| Release / audit sécurité | Aucun secret inclus, HTTP clair désactivé | Audit, TLS, base production, sauvegardes et test device requis |

Les blocages viennent des décisions ouvertes du document et des limites matérielles de cet environnement. Aucune ligne désactivée n’est présentée comme une intégration réelle.
