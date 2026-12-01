# Client RAM IA Linux

## État

Premier client Linux ajouté au projet desktop partagé. Il réutilise le client Java 17/Swing et le même backend que Windows/macOS. L’expérience Jarvis reste celle de RAM IA : conversation, historique, tâches, mémoire, vision avec consentement et missions Web avec confirmation.

Les adaptations locales Linux prennent en charge l’ouverture d’URL HTTPS via xdg-open, les panneaux de configuration GNOME/KDE reconnus et les notifications notify-send si disponibles. Les actions système sont lancées avec des arguments séparés, sans shell. Les actions sensibles demandent confirmation dans l’interface.

La voix native, le barge-in, l’accès global à l’écran, les automatisations natives et la validation réelle sur plusieurs distributions restent à faire. Le statut Linux est partiel, pas une parité complète.

## Configuration et lancement

```sh
RAMIA_API_BASE_URL=https://api.example sh ./gradlew -p apps/desktop :linux:run
sh ./gradlew -p apps/desktop :linux:installDist
```

## Paquets

```sh
sh ./gradlew -p apps/desktop :linux:packageAppImage
sh ./gradlew -p apps/desktop :linux:packageDeb
sh ./gradlew -p apps/desktop :linux:packageRpm
```

Les tâches Debian et RPM nécessitent respectivement dpkg-deb/fakeroot et rpmbuild. Les paquets, signatures et mises à jour automatiques ne sont pas publiés par ces commandes.
