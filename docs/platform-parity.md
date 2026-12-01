# État de parité par plateforme

Mise à jour : 1er décembre 2026. Les statuts décrivent le code présent sur la branche de développement, pas une validation sur chaque appareil ou système.

- [✓] vérifié par un test automatisé ou sur la plateforme concernée.
- [~] fonction présente dans le code, avec adaptation ou validation réelle restante.
- [!] capacité limitée par le système.
- [ ] non implémenté.

| Domaine | Android | Windows | macOS | Linux | Web |
|---|---:|---:|---:|---:|---:|
| Interface Jarvis / assistant texte | [~] | [~] client partagé | [~] client partagé | [~] client partagé | [~] |
| Historique, tâches et mémoires | [~] | [~] | [~] | [~] | [~] |
| Inscription, vérification et récupération du mot de passe | [~] | [~] | [~] | [~] | [~] |
| Abonnement PRO, SasPay, vérification et relance d’un paiement | [~] | [~] | [~] | [~] | [~] |
| Vision avec consentement | [~] | [~] | [~] | [~] | [~] |
| Web Agent et confirmations | [~] | [~] | [~] | [~] | [~] |
| Actions locales autorisées | [~] Android intents/accessibilité ponctuelle | [~] Windows allowlist | [~] Launch Services | [~] xdg-open, GNOME/KDE, notify-send | [!] navigateur limité |
| Dictée vocale | [~] SpeechRecognizer Android | [~] Java Sound + API transcription | [~] Java Sound + API transcription | [~] Java Sound + API transcription | [~] SpeechRecognition ou MediaRecorder→WAV→API transcription |
| Lecture vocale | [~] TextToSpeech Android | [~] System.Speech | [~] say | [~] espeak/espeak-ng/speech-dispatcher | [~] speechSynthesis si supportée |
| Notifications / rappels | [~] WorkManager, vérification toutes les 15 min | [~] boîte actualisée toutes les 30 s quand ouverte | [~] boîte actualisée toutes les 30 s quand ouverte | [~] boîte actualisée toutes les 30 s quand ouverte | [~] boîte actualisée toutes les 30 s quand ouverte |
| Automatisations | [~] rappels quotidiens côté serveur | [~] rappels planifiés côté serveur | [~] rappels planifiés côté serveur | [~] rappels planifiés côté serveur | [~] rappels planifiés côté serveur |
| Paquets installables | [~] APK à valider | [~] MSI/EXE à produire | [~] APP/DMG à produire | [~] DEB/RPM/app-image à produire | [~] site Web |

## Portée réelle des automatisations

L’interface permet maintenant de créer et gérer des rappels planifiés. Le moteur serveur prend en charge l’action `notification.remind` avec déclencheurs ONCE, DELAY, DAILY, WEEKLY et MONTHLY. Cette fonction requiert un plan Ultra ou Agent et un worker backend actif. Ce n’est pas encore un moteur général d’automatisations multi-étapes, d’intégrations arbitraires ou de contrôle permanent des appareils.

Le navigateur intégré Android désactive JavaScript et les cookies du navigateur personnel ; ses navigations HTTPS, liens et ressources distantes sont maintenant contrôlés par une politique DNS qui bloque les destinations privées et locales.

Sur Android, les rappels quotidiens sont créés via le serveur. WorkManager vérifie la boîte persistante et affiche une notification locale, avec permission Android. Sur Web et desktop, la boîte est actualisée lorsque sa page est ouverte ; aucune notification push Web ou desktop n’est revendiquée.

## Voix

Android utilise les services vocaux du système. Le Web utilise SpeechRecognition et speechSynthesis lorsque le navigateur les expose ; le texte reste disponible en cas d’absence de support. Les clients Windows, macOS et Linux disposent maintenant d’une capture micro explicite (Java Sound, WAV envoyé à l’API de transcription) et d’une lecture vocale locale (System.Speech, say, espeak/espeak-ng ou speech-dispatcher). Le Web utilise SpeechRecognition lorsqu’il est disponible, sinon enregistre le micro, convertit la capture en WAV PCM et la transmet à la même API. Les moteurs et permissions dépendent du système ; aucun essai matériel réel n’a encore été effectué.

## Linux : portée du premier incrément

Le client Linux réutilise shared/desktop-ui, le compte, l’API, le moteur Agent et les confirmations desktop. Les actions locales sont limitées à une liste autorisée. xdg-open ouvre des URL HTTPS validées ; les panneaux GNOME/KDE sont lancés par arguments explicites ; notify-send est facultatif. Aucun shell arbitraire, installation de paquet, lecture globale d’écran ou modification silencieuse de paramètres n’est exposé.

Les compilations Android, Windows, macOS et Linux sont suspendues pendant l’audit fonctionnel. Elles ne seront réactivées qu’après clôture des corrections et des vérifications de code. Les paquets et tests sur appareils/distributions réels restent à faire.

## Interface Jarvis commune

Les cinq clients utilisent la même référence visuelle : fond noir/bleu nuit, grand anneau extérieur bleu électrique, contour intérieur cyan, cœur circulaire bleu-noir avec halo central, onde sonore animée et message d’accueil blanc à l’intérieur sous l’onde. Les commandes et dimensions s’adaptent à l’écran ; la composition de l’orbe reste la même. L’animation est liée à l’écoute, à la réflexion et à la lecture vocale lorsque l’état est disponible. Les captures comparatives restent à effectuer après réactivation des vérifications de plateforme.
