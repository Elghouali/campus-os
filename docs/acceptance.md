# Recette V1.5 — ENSET Campus

Le workflow GitHub Actions lance les contrôles existants puis une recette Chromium sur les données fictives de son propre environnement Compose. Ne pas lancer ces scripts de création d'événements sur une base réelle.

## Critères automatisés

- Connexion Club/ADE, création d'un événement externe, soumission, publication ADE, consultation publique, recherche, calendrier et déconnexion.
- Affichage desktop 1440 × 900 et mobile simulé 390 × 844 ; absence de débordement horizontal et captures de chaque interface principale.
- 100 lectures HTTP publiques avec environ huit requêtes simultanées, zéro erreur et p95 inférieur ou égal à 3 secondes. Mesure indicative sur petit jeu de données ; le seuil est un budget de pilote, pas un SLA.
- Un relevé Docker CPU/mémoire/NET I/O est joint au rapport. Il s'agit d'un échantillon, pas de maxima observés.
- Artefact CI `campus-acceptance` : captures PNG et `performance.json`, rétention de 7 jours.

## Recette humaine obligatoire

1. Étudiant : trouver un club, filtrer les événements, inspecter un événement passé/à venir, naviguer au clavier et sur téléphone réel.
2. Club : créer un événement, faire une demande, corriger et resoumettre, consulter notification et galerie.
3. ADE : créer un club, transmettre/consigner un accord, gérer stock/blocages, exporter un rapport, effectuer une passation.
4. Vérifier lisibilité, langage, temps de réponse perceptible, messages d'erreur et adéquation aux procédures de l'ENSET.

Les captures doivent être relues par un humain. Le test automatique ne certifie ni l'accessibilité WCAG, ni la sécurité complète, ni la capacité de production. Aucun merge automatique; vérifier CI, recette métier et profil de déploiement avant mise en service.
