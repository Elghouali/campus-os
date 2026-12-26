<div align="center">

# CampusOS

### Plateforme modulaire de gestion de campus et de valorisation des données

**Campus Management · Observability · Data Engineering · Security by Design**

![Java 21](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot 4.2](https://img.shields.io/badge/Spring_Boot-4.2.0-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL 16](https://img.shields.io/badge/PostgreSQL-16-4169E1?logo=postgresql&logoColor=white)
![Python 3.12](https://img.shields.io/badge/Python-3.12-3776AB?logo=python&logoColor=white)
![Prometheus](https://img.shields.io/badge/Prometheus-Monitoring-E6522C?logo=prometheus&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)

[Présentation](#01--problématique-et-vision) · [Fonctionnalités](#03--fonctionnalités) · [Choix techniques](#05--choix-technologiques-et-justifications) · [Sécurité](#07--sécurité-et-confidentialité) · [Démarrage](#10--démarrage-local) · [Roadmap](#11--roadmap)

</div>

> **État au 26 décembre 2026 — pilote local.** V1.5 et V1.6 sont fusionnées dans `main`. V1.6.1 (refonte frontend) a passé la recette CI sur `62607e5` ; la [PR #8](https://github.com/Elghouali/campus-os/pull/8) porte la livraison. Données fictives uniquement ; aucune autorisation d'exploitation institutionnelle.

## 01 · Problématique et vision

La gestion de la vie étudiante et des ressources d'un établissement peut être dispersée entre fichiers Excel, emails, formulaires et échanges informels. Une demande de réservation doit alors être transmise, vérifiée, validée et parfois corrigée manuellement. Cette fragmentation rend difficiles la prévention des doubles réservations, le suivi des décisions et la production d'indicateurs fiables.

CampusOS propose un socle commun pour gérer ces opérations, enregistrer leurs états, assurer la cohérence des allocations, superviser la disponibilité technique des services et préparer une future exploitation analytique des données. Le premier cas d'usage est la coordination entre les clubs, l'ADE et l'inventaire d'un campus ; il ne prétend pas remplacer les procédures d'autorisation de l'administration.

**Objectifs :**

- Centraliser les événements, ressources, demandes et décisions dans un portail unique.
- Garantir que les allocations respectent les disponibilités et les capacités réelles.
- Rendre les opérations distribuées récupérables après une panne ou un rejeu.
- Séparer les données publiques des informations administratives privées.
- Observer les services sans rendre la gestion métier dépendante de la supervision.
- Construire progressivement une plateforme Data Engineering et analytique, avec des technologies proportionnées aux besoins.
- Privilégier la sécurité, la confidentialité et la maintenabilité, même si une migration technique est nécessaire.

## 02 · Aperçu du produit

Les images suivantes proviennent des véritables tests Chromium exécutés dans la [CI du 8 décembre 2026](https://github.com/Elghouali/campus-os/actions/runs/48058357804). Elles présentent l'interface historique V1.6 avec son identité visuelle historique « ENSET Campus » et des enregistrements fictifs de recette.

### Portail public et disponibilités

<table>
<tr><td width="50%"><b>Portail public</b><br/><img src="docs/images/public-home.png" alt="Portail public CampusOS, recherche, événements et clubs" width="100%"/></td><td width="50%"><b>Disponibilité des ressources</b><br/><img src="docs/images/availability.png" alt="Tableau des disponibilités des salles, terrains et équipements" width="100%"/></td></tr>
<tr><td><b>Calendrier des événements</b><br/><img src="docs/images/calendar.png" alt="Calendrier mensuel des événements publiés" width="100%"/></td><td><b>Traitement des demandes ADE</b><br/><img src="docs/images/ade-requests.png" alt="Espace de suivi des demandes et états des réservations" width="100%"/></td></tr>
</table>

### Espaces de travail et adaptation mobile

<table>
<tr><td width="70%"><b>Coordination administrative</b><br/><img src="docs/images/ade-home.png" alt="Espace de création de clubs et modération des événements ADE" width="100%"/></td><td width="30%"><b>Portail mobile</b><br/><img src="docs/images/mobile-home.png" alt="Portail CampusOS sur écran mobile" width="100%"/></td></tr>
</table>

[Captures de recette originales et rapport de performance (artefact CI, disponibilité limitée)](https://github.com/Elghouali/campus-os/actions/runs/48058357804)

### Refonte V1.6.1

Navigation responsive Club/ADE, annuaire public, profils de clubs, logos et couvertures modérés, édition des brouillons. [Recette Chromium V1.6.1 et captures CI](https://github.com/Elghouali/campus-os/actions/runs/48198221373) (artefacts à durée limitée). [Preuves et limites des tests](docs/frontend-testing-v1.6.1.md).

## 03 · Fonctionnalités

| Domaine | Fonctionnalités disponibles dans le pilote |
|---|---|
| Vie étudiante | Portail public, clubs, événements passés et à venir, recherche, calendrier, galeries modérées |
| Espace Club | Profil, création de brouillons, soumission des événements, demandes de ressources, suivi, notifications internes |
| Espace ADE | Création de clubs et comptes, passation de représentants, modération, suivi des demandes et consignation de la décision administrative |
| Inventaire | Salles, terrains, matériels, capacité et stock, disponibilités par créneau, blocages externes |
| Réservations | Validation du lot de ressources, prévention des conflits, opérations idempotentes, correction, annulation et reprise après panne |
| Publication | Un événement nécessitant des ressources internes n'est publié qu'après confirmation ; masquage temporaire réversible sans libération du stock ; annulation définitive avec compensation durable |
| Rapports | Statistiques par état, historique des opérations, export CSV agrégé |
| Observabilité | Collecte Prometheus, CPU processus et conteneur, mémoire conteneur et JVM, threads, connexions DB actives, débit HTTP, P95 et erreurs HTTP |
| Data API | Dashboard privé et API JSON en lecture seule, requêtes prédéfinies, métriques manquantes représentées comme inconnues |

**Périmètre différé :** Campus Residence (internats) et Campus Finance restent uniquement dans la planification, sans développement avant confirmation. Le traitement distribué, les pipelines métier, les logs/traces centralisés et l'IA ne sont pas encore implémentés.

## 04 · Architecture et responsabilités

Le pilote repose sur deux services métier et une couche Data optionnelle. Le dépôt est un monorepo ; les frontières applicatives et les bases restent séparées.

| Composant | Responsabilité | Communication / exposition |
|---|---|---|
| Reservation Service | Portail web, identité Club/ADE, événements, état des demandes, notifications et rapports | HTTP sur le port local `8080` (configurable) ; appelle Inventory |
| Inventory Service | Catalogue, disponibilités, calcul de capacité et allocations atomiques | API REST interne `8081` authentifiée ; aucun port hôte publié |
| Campus DB | Comptes, événements, demandes et historique | PostgreSQL 16, réseau isolé |
| Inventory DB | Ressources, occupations, opérations et allocations | PostgreSQL 16, réseau distinct |
| Prometheus | Collecte et stockage de séries temporelles techniques | Scrape interne des endpoints Actuator `9091` ; pas de port public |
| Data API | Requêtes bornées, cache, présentation et lecture des métriques | Python, interface locale privée `8090` ; ne lit pas les bases métier |

**Business Plane.** Le service Reservation orchestre le parcours métier et Inventory est l'autorité pour les disponibilités et les allocations. Aucun accès direct à la base d'un autre service.

**Data Plane.** Prometheus collecte périodiquement les métriques et le Data API expose un sous-ensemble contrôlé des observations. Cette couche ne modifie pas les données métier et peut être arrêtée sans empêcher une réservation. Ce comportement a été vérifié par un test de bout en bout réel.

**Pourquoi ne pas utiliser un monolithe ?** Un monolithe modulaire aurait réduit les coûts opérationnels pour un petit pilote. Nous avons choisi un découpage limité à deux services métier, car les contraintes d'allocation et les responsabilités de publication sont différentes, et parce que la collecte doit pouvoir évoluer indépendamment. Le coût supplémentaire est réel : appels réseau, cohérence entre services, observabilité, tests et exploitation. Nous évitons donc de multiplier les microservices sans raison métier.

## 05 · Choix technologiques et justifications

| Technologie | Rôle | Justification et compromis |
|---|---|---|
| Java 21 LTS | Backend métier | Typage statique, écosystème mature, transactions et outils d'entreprise. Une JVM consomme davantage de ressources qu'un petit service natif. |
| Spring Boot 4.2.0 | Framework applicatif | Injection de dépendances, MVC, validation, sécurité, tests et intégration. Migration de Boot 3.5 vers 4.2 pour corriger les alertes de sécurité remontées par Trivy, avec revalidation de la compatibilité. |
| Spring MVC + Thymeleaf | Portail web | Rendu côté serveur, peu de dépendances frontend et formulaires intégrés à Spring Security. Une SPA indépendante sera envisagée uniquement si des besoins interactifs la justifient. |
| Spring Security | Authentification et autorisation | Sessions, rôles, hachage des mots de passe, CSRF et chaînes de filtres dédiées aux endpoints de monitoring. Le profil actuel est une démo locale, pas un IAM de production. |
| Spring JDBC / JPA | Accès aux données | SQL explicite pour les workflows et transactions Campus ; JPA et JDBC pour l'inventaire. Les requêtes utilisent des paramètres. Le typage des DTO et la séparation des repositories restent à améliorer. |
| PostgreSQL 16 | Stockage transactionnel | Contraintes relationnelles, transactions ACID, index, verrouillage et maturité de l'écosystème. Deux bases évitent le partage implicite des données entre services. |
| Flyway | Migrations SQL | Versionnement des schémas, reproductibilité des installations et évolution sans modifier les migrations déjà appliquées. |
| REST / HTTP | Communication métier | Contrat simple, interopérable et facile à tester. Délais d'attente bornés ; pas de transaction distribuée ACID entre deux bases. |
| Micrometer + Actuator | Instrumentation | Métriques standard de Spring/JVM/HTTP, complétées par des lectures cgroups v2 pour la mémoire et le CPU du conteneur. Endpoints dédiés et protégés. |
| Prometheus | Stockage de métriques | Modèle pull, séries temporelles, PromQL, rétention bornée (7 jours / 512 MB configurés). Adapté à la télémétrie, pas à un entrepôt analytique métier. |
| Python 3.12 | Data API | Service léger, bibliothèque standard, faible surface de dépendances, cohérence avec le futur écosystème Data Engineering. Serveur HTTP du pilote à remplacer ou durcir pour la production. |
| Alpine Linux (Data API) | Runtime Python | Image minimale et réduction de la surface logicielle ; compatibilité musl à vérifier si des extensions natives sont introduites. |
| Docker / Compose V2 | Environnement local | Construction reproductible, réseaux et volumes isolés, démonstration complète sans cluster Kubernetes. Compose n'est pas une solution de haute disponibilité multi-nœuds. |
| Maven | Build Java multi-module | Gestion centralisée des dépendances, cycle de build et vérification reproductibles. |
| JUnit / MockMvc / unittest | Tests | Tests unitaires, intégration, comportement HTTP et autorisations. |
| Playwright / Chromium | Recette navigateur | Vérifie les parcours utilisateurs sur desktop et mobile avec de vraies pages. |
| GitHub Actions / Trivy | CI et contrôle de sécurité | Builds, tests, secrets et vulnérabilités des images applicatives. Les findings HIGH/CRITICAL bloquent le workflow. |

### Technologies envisagées, mais non intégrées

ClickHouse est prévu pour les requêtes analytiques sur les données métier ; OpenTelemetry pour les traces et logs corrélés ; Kafka pour le streaming si les exigences de découplage et de débit le justifient ; Spark pour les traitements distribués lorsque le volume dépasse les capacités d'un traitement simple. Ces outils ne doivent pas être ajoutés pour enrichir artificiellement la stack. Leurs coûts, schémas, sécurité et besoins opérationnels seront évalués avant intégration.

## 06 · Cohérence distribuée et résilience

La disponibilité d'une ressource est calculée sur le créneau demandé en tenant compte du pic d'occupation simultanée, et non simplement de la somme des réservations qui se chevauchent. Inventory sérialise les écritures d'allocation et de catalogue avec un verrou transactionnel PostgreSQL. Le contrôle et l'enregistrement du lot se font dans la même transaction ; le lot est accepté entièrement ou refusé. Ce verrou global est un compromis volontaire pour le pilote : il réduit la concurrence maximale et pourra être affiné après des mesures de charge.

Une demande confirmée est un état métier distinct de la publication. Le service Reservation persiste une opération et son identifiant avant d'appeler Inventory. Si une réponse réseau est perdue, le même identifiant est rejoué ; Inventory renvoie le résultat mémorisé et rejette une réutilisation avec un contenu différent. La reprise périodique traite les opérations en attente. L'annulation définitive d'un événement déclenche la libération de son allocation ; si une confirmation arrive après l'annulation, une compensation est enregistrée et rejouée jusqu'à aboutissement.

Cette approche est une orchestration avec opérations durables et compensations, proche d'une saga ; elle ne garantit pas une transaction ACID globale ni une disponibilité parfaite. Une opération en attente ne doit pas être présentée comme confirmée. Les événements masqués ne sont pas publics mais conservent les ressources réservées.

## 07 · Sécurité et confidentialité

**Principe : Security by Design, Privacy by Design, Secure by Default.** Les décisions de sécurité priment sur la rapidité de livraison.

| Contrôle implémenté dans le pilote | Risque réduit |
|---|---|
| RBAC Club/ADE, vérification de propriété | Accès croisé et actions non autorisées |
| Désactivation d'un ancien représentant et contrôle des sessions | Réutilisation des anciens accès |
| Protection CSRF et politique CSP | Requêtes forgées et surface de scripts non autorisés |
| SQL paramétré et contraintes DB | Injection SQL et incohérences |
| Réencodage JPEG/PNG, dimensions et taille bornées, modération | Contenu inattendu et métadonnées intégrées |
| Réseaux Docker distincts, seuls ports web/data liés à localhost | Exposition involontaire des services et bases |
| Identité de scraping dédiée, Actuator limité, API Data privée | Accès non autorisé à la télémétrie |
| PromQL en liste blanche, requêtes bornées, cache et limites de concurrence | Requêtes arbitraires et charge excessive sur la collecte |
| Secrets hors Git, conteneurs applicatifs non-root | Exposition de secrets et privilèges superflus |
| Scans Trivy bloquants | Détection des secrets et vulnérabilités HIGH/CRITICAL dans le périmètre scanné |

**Exemple concret de sécurité :** les premiers scans ont signalé des alertes Jackson, Tomcat, JDBC et Spring MVC, ainsi que des packages système dans le runtime Python. Les correctifs compatibles ont été appliqués, puis la stack Java a migré vers Spring Boot 4.2 et le runtime Python a été réduit à Alpine. Les trois images applicatives ont ensuite obtenu zéro finding HIGH/CRITICAL dans la CI du 8 décembre. Ce résultat est daté, dépend des bases de vulnérabilités et ne garantit pas l'absence de failles inconnues.

**Avant déploiement réel :** authentification nominative et MFA selon les risques, TLS navigateur et interservices, coffre et rotation des secrets, rate limiting, autorisations et séparation par établissement, durcissement de l'infrastructure, SAST/DAST, revue de menace, revue des dépendances et de toutes les images tierces, audit indépendant, conservation/minimisation des données, plan d'incident, restauration en conditions représentatives. Aucun secret de production ni donnée réelle d'étudiant ne doit être utilisé dans le pilote.

[Référentiel sécurité (branche Data)](https://github.com/Elghouali/campus-os/blob/feat/data-platform/docs/security-baseline.md) · [Remédiation de l'audit](https://github.com/Elghouali/campus-os/blob/feat/data-platform/docs/audit-remediation.md)

## 08 · Qualité logicielle et résultats de validation

Résultats des commits `326661d` (Campus) et `09840e5` (Data), vérifiés le 8 décembre 2026 :

| Indicateur | Résultat |
|---|---:|
| Workflows CI réussis | 5 / 5 |
| Jobs réussis | 7 / 7 |
| Tests Java sur la branche Data | 23 / 23 |
| Tests Python | 7 / 7 |
| Findings HIGH/CRITICAL sur les 3 images applicatives | 0 |
| Tables PostgreSQL restaurées et contrôlées par empreinte | 17 |
| P95 des lectures publiques | 125,54 ms |
| Débit du benchmark CI | 35,4 requêtes/s |

Les tests réels couvrent notamment les conflits et allocations, les rôles, le CSRF, les informations privées, la publication, le masquage, la reprise après panne, la compensation, les sauvegardes/restaurations, Chromium desktop/mobile et le fonctionnement métier après arrêt du monitoring.

Le benchmark est un test de lectures publiques sur un runner CI, pas un engagement SLA ou une mesure de capacité de production. La couverture de lignes n'est pas mesurée ici ; un test réussi ne prouve pas qu'un scénario non couvert est sûr.

| Branche | Vérification | Exécution |
|---|---|---|
| Campus V1.5 | Fonctionnel | [48058343022](https://github.com/Elghouali/campus-os/actions/runs/48058343022) |
| Campus V1.5 | Sécurité | [48058342748](https://github.com/Elghouali/campus-os/actions/runs/48058342748) |
| Data V1.6 | Fonctionnel | [48058357804](https://github.com/Elghouali/campus-os/actions/runs/48058357804) |
| Data V1.6 | Sécurité | [48058357741](https://github.com/Elghouali/campus-os/actions/runs/48058357741) |
| Data V1.6 | Collecte / isolation | [48058357734](https://github.com/Elghouali/campus-os/actions/runs/48058357734) |

## 09 · Organisation du dépôt applicatif

La structure ci-dessous correspond à la branche `feat/data-platform`, également intégré dans `main` depuis la fusion V1.6.

```text
campus-os/
├── inventory-service/       # Catalogue, occupations, allocation
├── reservation-service/     # Portail, comptes et workflows métier
├── data-platform/           # Collecteurs, Data API et tests
├── scripts/                 # Recette, sécurité, restauration, benchmark
├── docs/                    # Conception, exploitation, audit et sécurité
├── .github/workflows/       # Vérifications fonctionnelles et sécurité
├── compose.yaml             # Business Plane
├── compose.data.yaml        # Extension Data Plane optionnelle
├── Dockerfile               # Build multi-stage Java
├── pom.xml                  # Parent Maven
└── .env.example             # Configuration sans secrets
```

## 10 · Démarrage local

Prérequis : Git, accès au dépôt, Docker Engine ou Docker Desktop et Compose V2. Aucun Java ni Maven n'est requis pour exécuter la démo via Compose.

```bash
git clone https://github.com/Elghouali/campus-os.git
cd campus-os
```

Copier `.env.example` vers `.env` uniquement si ce fichier n'existe pas déjà. Renseigner des secrets aléatoires, différents et longs (32 caractères hexadécimaux générés individuellement conviennent au pilote). Ne jamais publier `.env`.

| Variable | Usage |
|---|---|
| `CAMPUS_DB_PASSWORD` | Base Campus |
| `INVENTORY_DB_PASSWORD` | Base Inventory |
| `INVENTORY_API_PASSWORD` | Appels entre services |
| `CLUB_DEMO_PASSWORD` | Compte fictif club-demo |
| `ADE_DEMO_PASSWORD` | Compte fictif ade-demo |
| `METRICS_PASSWORD` | Scraping Actuator (Data optionnelle) |
| `DATA_ADMIN_PASSWORD` | Accès data-admin (Data optionnelle) |
| `WEB_PORT`, `DATA_PORT` | Ports locaux, par défaut 8080 et 8090 |

**Campus seul**

```bash
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

**Campus avec Data Platform**

```bash
docker compose -f compose.yaml -f compose.data.yaml config --quiet
docker compose -f compose.yaml -f compose.data.yaml up -d --build
docker compose -f compose.yaml -f compose.data.yaml ps
```

| Accès | URL / compte |
|---|---|
| Portail | http://localhost:8080/ |
| Espace privé | http://localhost:8080/workspace — club-demo ou ade-demo |
| Calendrier | http://localhost:8080/calendar |
| Data dashboard (optionnel) | http://localhost:8090/ — data-admin |
| JSON de monitoring | http://localhost:8090/api/overview — data-admin |

Les comptes et mots de passe PostgreSQL sont initialisés sur des volumes neufs. Modifier le fichier `.env` ne réinitialise pas automatiquement les comptes déjà persistés. Pour le diagnostic, utiliser `docker compose ps -a` et `docker compose logs --tail=80`, avec les mêmes fichiers Compose que lors du démarrage.

Pour arrêter le pilote avec Data : `docker compose -f compose.yaml -f compose.data.yaml down`. Sans Data : `docker compose down`. **Ne pas ajouter `--volumes` si les données doivent être conservées.** Ce paramètre efface les volumes.

[Guide d'exploitation et sauvegardes](https://github.com/Elghouali/campus-os/blob/feat/data-platform/docs/operations.md) · [Guide Data](https://github.com/Elghouali/campus-os/blob/feat/data-platform/data-platform/README.md)

## 11 · Roadmap

| Version | Objectif | État |
|---|---|---|
| V1.0–V1.4 | Disponibilités, portail, événements, demandes, allocations | Implémenté |
| V1.5 | Gestion Campus, résilience, audit et sécurité | Fusionnée |
| V1.6 | Collecte de métriques, Data API et indépendance | CI validée, acceptation/merge en attente |
| V1.6.1 | Refonte frontend, profils publics, modération des visuels | Recette CI validée ; livraison en cours |
| V1.7 | Observabilité avancée : hôte, conteneurs, PostgreSQL, alertes et historique | Prochaine étape après stabilisation |
| V1.8 | Logs et traces distribuées, corrélation | Planifié |
| V1.9 | Pipelines ETL/ELT, données métier, qualité et stockage analytique | Planifié |
| V2.0 | Business Analytics et Data Explorer | Planifié |
| V2.1 | Streaming et traitement distribué selon la charge mesurée | Planifié |
| V2.2 | Intelligence analytique et détection d'anomalies | Planifié |
| V2.3 | Administration et isolation multi-établissements | Planifié |
| V3.0 | Déploiement cloud sécurisé et préparation production | Planifié |
| Extensions | Campus Residence et Campus Finance | En attente de confirmation explicite |

## 12 · Documentation et gouvernance

- [Conception initiale](docs/overview.md) et [blueprint technique](docs/blueprint.md) : historique du projet.
- [Branche Campus](https://github.com/Elghouali/campus-os/tree/feat/v1-availability) et [branche Data](https://github.com/Elghouali/campus-os/tree/feat/data-platform).
- [GitHub Actions](https://github.com/Elghouali/campus-os/actions) : preuves de vérification.
- Toute modification d'architecture majeure, tout changement de périmètre ou de traitement des données doit être revu. Une fusion nécessite des contrôles réussis et une validation explicite.
- Le code et les données de démonstration ne sont pas une autorisation d'exploitation ni une affiliation officielle de l'établissement.

---

<div align="center">

**CampusOS — Construire un socle fiable avant de développer la complexité.**

Projet d'ingénierie logicielle, Data Engineering et Cloud Computing.

</div>
