# ENSET Réservations

Plateforme de demandes de salles, de terrain et de matériel pour les clubs de l’ENSET. Un dépôt, deux services Spring Boot, une interface web.

- [Overview et parcours](docs/overview.md)
- [Blueprint technique](docs/blueprint.md)

## V1 · premier incrément

**Disponible** : tableau de disponibilité par date et créneau, avec salles, terrain et stock de matériel, alimenté par Inventory. Connexion de démo Club ou ADE et traitement explicite des indisponibilités techniques.

**Pas encore implémenté** : création et validation des demandes, comptes nominatifs persistés, modifications du catalogue via UI, réservation de ressources et chatbot. Les données fournies sont fictives; ce profil n’est pas destiné à la production.

## Démarrer la démonstration

1. Installer Docker et Docker Compose. Copier .env.example vers .env puis renseigner quatre mots de passe distincts et aléatoires. Le mot de passe API doit faire au moins 16 caractères et les deux mots de passe de connexion au moins 12.
2. Exécuter `docker compose up --build`.
3. Ouvrir `http://localhost:8080` (ou le port WEB_PORT). Se connecter avec `club-demo` ou `ade-demo` et le mot de passe correspondant dans .env.
4. Choisir le 16/12/2026, 10:00–12:00, heure de Casablanca : la salle démo A est occupée, la B est disponible et la C est indisponible. Les données de démonstration sont datées pour rendre la vérification reproductible.

Seule l’interface web est exposée sur localhost. Inventory et PostgreSQL ne publient pas de port. Ne pas réutiliser un volume de démo pour un futur déploiement réel.

### Vérifier

Java 21 et Maven : `mvn verify`. Les tests Inventory utilisent H2 en local par défaut; la CI utilise PostgreSQL avec une base de test dédiée, jamais une base existante avec des données. Le portail Reservation ne possède pas encore de base : elle sera ajoutée avec le cycle de vie des demandes.

En cas de panne d’Inventory, le portail affiche « Disponibilité non vérifiée » plutôt que des créneaux libres.
