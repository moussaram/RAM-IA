# État de parité par plateforme

Référence : client Android. Les statuts décrivent le code présent, pas une promesse de parité ni une validation sur chaque OS.

- [✓] vérifié sur la plateforme concernée.
- [~] socle présent, adaptation ou validation restante.
- [!] capacité limitée par le système.
- [ ] non implémenté.

| Domaine | Android | Windows | macOS | Linux | Web |
|---|---:|---:|---:|---:|---:|
| Client RAM IA / identité Jarvis | [✓] | [~] | [~] | [~] client partagé ajouté | [~] |
| Assistant texte et agent backend | [~] | [~] | [~] | [~] API commune | [~] |
| Historique, tâches et mémoires | [~] | [~] | [~] | [~] écrans desktop partagés | [~] |
| Vision et Web Agent avec confirmation | [~] | [~] | [~] | [~] parcours desktop partagé | [~] |
| Actions locales autorisées | [~] Android intents | [~] Windows allowlist | [~] Launch Services | [~] xdg-open, GNOME/KDE, notify-send | [!] navigateur limité |
| Capture micro et transcription | [✓] | [ ] | [ ] | [ ] | [ ] |
| Synthèse vocale et interruption | [✓] | [ ] | [ ] | [ ] | [ ] |
| Notifications natives | [~] | [~] à vérifier | [~] à vérifier | [~] notify-send si disponible | [~] permission navigateur |
| Automatisations locales persistantes | [~] | [ ] | [ ] | [ ] | [!] navigateur limité |
| Paquets installables | [~] APK à valider | [~] MSI/EXE à produire | [~] APP/DMG à produire | [~] AppImage/DEB/RPM à produire | [~] site Web |

## Linux : portée du premier incrément

Le client Linux réutilise shared/desktop-ui, le compte, l’API, le moteur Agent et les confirmations desktop. Les actions locales sont limitées à une liste autorisée. xdg-open ouvre uniquement des URL HTTPS validées; les panneaux GNOME/KDE sont lancés par arguments explicites; notify-send est facultatif. Aucun shell arbitraire, installation de paquet, lecture globale d’écran ou modification silencieuse de paramètres n’est exposé.

La voix native, le barge-in, les notifications persistantes et les automatisations locales restent à implémenter. Le statut Linux est partiel tant que le build CI et les tests sur distributions réelles ne sont pas réussis.
