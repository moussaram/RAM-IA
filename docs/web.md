# Client Web RAM IA

Le client applicatif se trouve sous `website/assistant/`; le site public est séparé. Le client Web utilise les mêmes routes backend que les autres plateformes et stocke les jetons de session dans `sessionStorage`, ce qui limite leur persistance à l’onglet mais les rend accessibles au JavaScript de la page en cas de faille XSS.

Fonctions visibles dans le code : connexion/renouvellement, chat, sélection d’historique, mémoire, liste de tâches et automatisations, vision avec consentement, Web Agent avec confirmations, abonnement et profil. L’inscription et vérification passent par les pages publiques, pas par le shell assistant. La voix, l’édition des automatisations et la gestion complète du compte ne sont pas au niveau Android. Le navigateur ne peut pas exécuter des actions système natives générales ni garantir des automatisations lorsque l’onglet est fermé.

Le client ne fonctionne contre un service réel qu’après configuration d’un proxy HTTPS `/api` et de l’API. À vérifier avant publication : CSP stricte, protection XSS, politique de stockage des sessions, accessibilité clavier, tests responsive sur navigateurs réels et tests API en préproduction.
