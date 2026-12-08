# ENSET Campus

Plateforme de demandes de salles, de terrain et de matériel pour les clubs de l’ENSET. Un dépôt, deux services Spring Boot, une interface web.

- [Overview et parcours](docs/overview.md)
- [Blueprint technique](docs/blueprint.md)

## V1 · premier incrément

**Disponible** : tableau de disponibilité par date et créneau, avec salles, terrain et stock de matériel, alimenté par Inventory. Connexion de démo Club ou ADE et traitement explicite des indisponibilités techniques.

**Portail Campus** : portail public, profils des clubs, événements à venir et passés, comptes Club persistés, création de clubs par l’ADE et modération des publications. Ouvrir `/` pour le portail, `/workspace` pour l’espace privé. La publication est distincte de l'allocation ; une réservation interne doit être confirmée avant publication.

**Demandes de ressources (nouvel incrément)** : créer un événement, demander les ressources, transmettre via ADE, consigner la décision, confirmer le lot de manière transactionnelle, reprendre une opération en attente ou annuler. Une publication nécessitant des ressources internes n'est visible qu'après confirmation. La reprise après panne est automatique toutes les 60 secondes ou manuelle via l'ADE, avec le même identifiant d'opération.

**Organisation** : calendrier public par mois, catalogue et blocages externes gérés par l'ADE, journal des demandes et publications côté club, rapport par état côté ADE. Voir [exploitation](docs/operations.md).

**Publications et accès** : recherche simple, galerie JPEG/PNG modérée par l’ADE, passation de représentant avec désactivation de l’ancien compte et conservation de l’historique. Les photos sont réencodées pour supprimer les métadonnées ; elles ne sont accessibles publiquement qu’après approbation et publication valide de l’événement.

**Suivi** : notifications internes non lues, historique, export CSV des statistiques et reprise automatique des opérations en attente. Les notes de transmission et d’accord restent privées à l’ADE ; seuls les motifs de correction/refus sont visibles du club.

**Pas encore implémenté** : notifications externes (email/push), renouvellement autonome des mots de passe, profil production sécurisé et chatbot. Les données fournies sont fictives; ce profil n’est pas destiné à la production.

## Démarrage local avec Docker Compose

La V1 se lance sans installer Java ni Maven sur le poste. Il faut Git et un Docker en cours d’exécution : Docker Desktop sous Windows ou Docker Engine et le plugin Compose V2 sous Linux. Ouvrir PowerShell ou un terminal Bash.

### 1. Récupérer la branche V1

```sh
git --version
docker compose version
docker info
git clone --branch feat/v1-availability https://github.com/Elghouali/enset-reservations.git
cd enset-reservations
```

Si le dépôt est déjà cloné, ouvrir son dossier et faire `git fetch origin`, puis `git switch feat/v1-availability` et `git pull --ff-only`. Après fusion de la PR, la V1 sera aussi disponible sur `main`.

### 2. Créer le fichier de configuration local

Ne pas recopier le modèle si `.env` existe déjà : ouvrir le fichier existant.

**Windows (PowerShell)**

```powershell
if (-not (Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

**Linux (Bash)**

```bash
[ -f .env ] || cp .env.example .env
nano .env
```

Renseigner cinq mots de passe **aléatoires et différents**. Pour cette démo, des valeurs de 24 à 32 caractères alphanumériques évitent les problèmes de guillemets ou d’interpolation. L’API exige au moins 16 caractères et les comptes web au moins 12.

- `CAMPUS_DB_PASSWORD` : mot de passe de la base Campus.
- `INVENTORY_DB_PASSWORD` : mot de passe PostgreSQL.
- `INVENTORY_API_PASSWORD` : secret entre Reservation et Inventory.
- `CLUB_DEMO_PASSWORD` : connexion web `club-demo`.
- `ADE_DEMO_PASSWORD` : connexion web `ade-demo`.

Laisser `WEB_PORT=8080`, ou choisir `8082` si 8080 est déjà utilisé. Enregistrer le fichier. Ne jamais commiter `.env`, ni partager son contenu.

### 3. Valider et lancer

Depuis le dossier contenant `compose.yaml` :

```sh
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Si la validation échoue, corriger `.env` avant de lancer `up`. La [validation silencieuse](https://docs.docker.com/reference/cli/docker/compose/config/) évite d’afficher les secrets interpolés dans le terminal.

Ouvrir [http://localhost:8080](http://localhost:8080) (ou le port choisi). Se connecter avec `club-demo` ou `ade-demo` et le mot de passe correspondant dans `.env`. Choisir le **16 décembre 2026, de 10:00 à 12:00** (heure de Casablanca) : salle démo A occupée, B disponible, C indisponible et **1 micro sur 3** disponible.

Seule l’interface web est exposée sur `127.0.0.1`, port `8080` par défaut (`WEB_PORT` pour le changer). Inventory écoute sur `8081` et PostgreSQL sur `5432` dans leurs réseaux Docker, sans publication sur le poste. Ce profil et ses données fictives ne sont pas destinés à un déploiement réel. Pour tester toutes les fonctionnalités, ouvrir / puis Espace privé, ou utiliser /workspace après connexion. Les comptes de démonstration servent à l’amorçage uniquement.

### 4. Diagnostiquer ou arrêter

```sh
docker compose ps -a
docker compose logs --tail=80 inventory-db inventory-service reservation-service
docker compose logs -f reservation-service
```

`Ctrl+C` quitte le suivi des logs sans arrêter les conteneurs lancés en arrière-plan. Si le portail n’est pas accessible, vérifier que Docker est lancé, que `reservation-service` est démarré et que le port n’est pas pris. Si le dashboard indique « Disponibilité non vérifiée », vérifier les logs d’Inventory et de PostgreSQL.

```sh
docker compose down
```

Cette commande arrête la démo et conserve les données des deux bases PostgreSQL. **Uniquement pour réinitialiser une démo sans données à garder**, `docker compose down --volumes` supprime les volumes PostgreSQL avant le prochain démarrage. Les comptes de démonstration sont initialisés une seule fois dans la base Campus. Une modification de leurs mots de passe dans .env ne les réinitialise pas. Une modification du mot de passe PostgreSQL dans `.env` ne change pas celui d’une base déjà initialisée. [Documentation Docker sur l’arrêt et les volumes](https://docs.docker.com/reference/cli/docker/compose/down/).

### Tests pour le développement

Avec Java 21 et Maven installés localement :

```sh
java -version
mvn -version
mvn verify
```

Inventory utilise H2 par défaut pour les tests locaux. La CI exécute aussi les tests sur PostgreSQL avec une base dédiée : ne jamais pointer les variables `TEST_INVENTORY_*` vers une base contenant des données à conserver.

## Plateforme Data (optionnelle, V1.6)

Voir [Data Platform](data-platform/README.md) pour le profil de collecte et le dashboard privé. L'application Campus reste utilisable sans cette couche.
