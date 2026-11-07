# Décisions ouvertes et dépendances externes

Le document RAM IA v2 demande de poser ces choix plutôt que d’inventer des fournisseurs ou des accès :

1. **Fournisseur IA et budget** : OpenAI est choisi pour le cerveau conversationnel et la voix de sortie. Il reste à fournir la clé secrète et fixer le budget/limites fournisseur. Vision reste sans fournisseur.
2. **Backend** : le prototype utilise FastAPI + SQLite, choix technique provisoire pris pour avancer. Ce choix reste remplaçable ; SQLite convient uniquement au développement initial.
3. **SaaPay** : fournir la documentation officielle complète (initialisation, devises, méthodes, statuts, vérification et signature webhook). Le checkout, la vérification de paiement côté serveur et le webhook signé/idempotent sont présents dans le code. La configuration marchand et la validation sandbox restent requises avant d’activer le parcours en production.
4. **Versions et appareils Android** : minSdk 26 et target/compile API 36. Le target 36 suit les exigences Google Play en vigueur pour les nouvelles applications depuis le 31 août 2026. Les App Functions restent indisponibles jusqu’à vérification sur les appareils visés.
5. **Rétention audio/images** : RAM IA ne conserve pas le WAV d’entrée ; OpenAI peut appliquer ses règles de service. Le MP3 de sortie reste temporairement dans le cache de l’application pendant la lecture puis est supprimé. Une intégration Vision attend le choix du fournisseur et la vérification de sa rétention.
6. **Réseaux sociaux** : RAM prépare des brouillons au moyen des intents Android. Aucun compte/page éligible ni OAuth officiel n’a été fourni ; publication et envoi automatisés restent désactivés.
7. **Identité visuelle/marque** : vérifier les éléments graphiques et le nom avant commercialisation.

Le porteur a précisé que `MoussaRam` est un projet distinct. RAM IA est donc développé de zéro et aucun code de ce projet n’a été repris.

## Garde-fous implémentés

- Aucun secret IA/SaaPay dans l’APK ou le dépôt ; les jetons de session locaux sont chiffrés avec Android Keystore.
- Client Android configuré pour HTTPS uniquement ; base URL par défaut `.invalid`.
- Confirmation avant tout appel sortant ; ouverture de l’écran Wi-Fi présentée comme une redirection, jamais comme un changement effectué.
- Demande microphone après consentement ponctuel ; l’audio est transmis à OpenAI pour transcription avant envoi du texte transcrit au cerveau.
- Images choisies par l’utilisateur, consentement avant envoi, limite 8 Mo, aucun enregistrement disque.
- Navigateur WebView isolé et vidé à la fermeture ; actions de navigation et formulaires manuels.
- Missions navigateur agentiques via Chromium Playwright isolé par compte et Responses computer ; captures observées à chaque tour, durée et nombre d’actions bornés, URL publiques HTTPS seulement, confirmations sur saisies/actions à risque, secrets d’authentification bloqués.
- Appels, messages et brouillons exigent une confirmation RAM ; l’utilisateur termine l’appel ou l’envoi dans l’application cible. La lecture d’écran est ponctuelle, en lecture seule, et demande activation Accessibilité puis confirmation avant envoi du texte visible à OpenAI.
- Aucune capacité indisponible ne produit un résultat de succès supposé.
