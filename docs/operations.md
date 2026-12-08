# Exploitation du pilote

Le profil demo reste exclusivement local, lié à 127.0.0.1. Les deux bases sont isolées; ne pas exposer Inventory ni PostgreSQL. Les comptes de démonstration ne conviennent pas à la production. La gestion des ressources et les blocages externes partagent le verrou transactionnel des allocations : toute modification qui invaliderait une occupation future est refusée. Les blocages ne peuvent supprimer une allocation confirmée.

## Sauvegardes et restauration

Arrêter les écritures via le portail avant une sauvegarde cohérente des deux bases; reprendre après vérification des deux commandes. Ne pas conserver les dumps dans Git. Sur Bash :

```sh
umask 077
mkdir -p backups
docker compose stop reservation-service inventory-service
docker compose exec -T campus-db pg_dump -U campus -Fc campus > backups/campus.dump
docker compose exec -T inventory-db pg_dump -U inventory -Fc inventory > backups/inventory.dump
docker compose start inventory-service reservation-service
```

Tester la restauration sur des bases séparées, jamais directement sur le pilote. Vérifier les demandes et allocations en cours et reprendre les opérations avec le même identifiant. Un test de restauration réel est obligatoire avant mise en service.

## Avant production

Valider les règles de l'ADE, mettre en place un profil distinct avec authentification nominative, rotation des mots de passe et validation des mécanismes de révocation des comptes et sessions, TLS côté navigateur et interservices, gestion des secrets, limites de requêtes, santé et supervision des services, tests de restauration, tests de charge et revue des dépendances. Dependabot est configuré mais ne constitue pas un audit de sécurité. Le calendrier public n'affiche que des événements publiés et confirmés si une réservation interne est nécessaire. Les journaux restent privés.
