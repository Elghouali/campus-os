# Blueprint technique

# Architecture Spring Boot

```mermaid
flowchart LR
  C[Représentant du club] -->|HTTPS| R[Reservation Service et interface web]
  A[Référent ADE] -->|HTTPS| R
  A -. demandes et décisions hors plateforme .- E[Administration]
  R -->|API interne authentifiée| I[Inventory Service]
  R --> D1[(PostgreSQL Reservation)]
  I --> D2[(PostgreSQL Inventory)]
```

- **Reservation Service** : Spring MVC, Thymeleaf et Spring Security pour l’interface et les comptes; gestion des demandes, transitions, décisions ADE et reprise des opérations. Il ne modifie jamais directement une allocation.

- **Inventory Service** : catalogue des salles, terrain et équipements, stock réservable, blocages externes, agenda et allocations. Seul ce service peut confirmer ou libérer les ressources. Il n’est pas exposé au navigateur.

- **Données et lancement** : Spring Data JPA, PostgreSQL, Flyway et Maven. Un dépôt avec `reservation-service/`, `inventory-service/`, `docs/` et `compose.yaml`; deux exécutables. Au pilote, deux bases et deux utilisateurs distincts peuvent partager un serveur PostgreSQL. Aucun accès direct d’un service à la base de l’autre.

- **Exploitation** : HTTPS, autorisations serveur, sessions et CSRF pour le web, authentification sur le lien interne, secrets hors Git, journaux corrélés par identifiant de demande, sauvegardes avec test de restauration, CI pour les deux services. Pas de Gateway, Eureka, Kafka ni Kubernetes au pilote. La capacité des services peut évoluer séparément sans contourner la vérification en base d’un même créneau.

# Données et confirmation fiable

| Base | Entités principales |
| --- | --- |
| Reservation | Club, Compte, Demande, Ligne de demande, Événement de suivi, Travail de confirmation ou d’annulation. Les ressources sont référencées par identifiant; pas de clé étrangère vers Inventory. |
| Inventory | Ressource (type, stock, état), Blocage externe, Allocation (demande, ressource, créneau, quantité), Résultat d’opération (identifiant unique de tentative). |

Après l’accord de l’administration, Reservation enregistre l’état **Confirmation en cours** et une opération durable dans la même transaction. Il transmet ensuite à Inventory la demande figée, le lot et l’identifiant de tentative. Inventory verrouille les ressources concernées dans un ordre stable, puis contrôle les occupations dans une transaction : si une seule ligne est impossible, aucune n’est allouée. Reservation n’affiche **Confirmée** qu’après succès. [Verrous PostgreSQL](https://www.postgresql.org/docs/current/explicit-locking.html)

Si Inventory a validé mais que la réponse réseau se perd, Reservation rejoue **la même tentative**; Inventory renvoie le résultat existant sans créer de doublon. Un vrai conflit retourne **À résoudre**; après résolution, une nouvelle tentative est explicite. Même principe pour libérer une réservation. Si Inventory est indisponible, l’interface ne déduit ni échec définitif ni disponibilité. [Transactions locales et reprise idempotente entre services](https://learn.microsoft.com/en-us/azure/architecture/patterns/saga)

Lors d’un changement de stock ou d’une nouvelle indisponibilité externe, l’ADE voit les allocations futures concernées. Une modification du catalogue ne doit pas effacer silencieusement des engagements déjà confirmés.

# Blueprint de mise en œuvre

| Bloc à concevoir | Entrée et sortie attendues | Règle à vérifier |
| --- | --- | --- |
| Accès | Invitation nominative puis connexion; passation avec maintien de l’historique. | Un représentant actif par club et un référent ADE; aucun compte administration. |
| Dépôt et suivi | Le club soumet le formulaire et voit une référence, un état et les prochaines actions autorisées. | Le serveur déduit le club du compte; il ne fait pas confiance au rôle ou au statut envoyés par l’écran. |
| Bureau ADE | File de traitement, retour pour correction, transmission, décision et traitement des conflits. | Distinguer le retour administratif de la confirmation technique; séparer motif visible et note interne. |
| Tableau de disponibilité et catalogue | Toutes les salles sur une vue commune filtrée par date et créneau; accès direct au formulaire avec la salle et le créneau présélectionnés. L’ADE gère le catalogue et les blocages. | Inventory fournit les statuts; consulter « disponible » ne bloque pas la salle et l’application la revérifie avant confirmation. |
| Continuité | Reprise après perte de réseau, indisponibilité d’Inventory ou changement de référent. | Pas de doublon ni d’état final inventé; une opération en cours reste visible et traçable. |

**Contrat entre les deux services.** Reservation lit le catalogue et l’agenda d’Inventory. Pour confirmer, il envoie l’identifiant de la demande, celui de la tentative, le créneau et toutes les quantités. Les seules issues finales sont succès ou conflit métier; une panne ou un délai dépassé déclenche une reprise du même identifiant. Pour annuler, l’appel de libération est également rejouable. Le journal ADE garde la décision et sa référence, indépendamment du résultat des allocations.

**Ordre d’un test de démonstration.** Un club dépose une demande combinée; l’ADE transmet et note l’accord; l’agenda affiche l’occupation; un second club demande le même terrain ou une quantité indisponible; le système ne confirme pas la seconde demande et explique le conflit. Terminer avec une annulation et la réouverture du créneau. Le premier parcours de démonstration n’utilise pas le chatbot.

# Chatbot de saisie optionnel

Le club écrit « Bghina kickoff jeudi à 16h, salle B et 2 micros ». Le chatbot propose un **brouillon** avec des champs lisibles, fait préciser la date exacte ou l’heure de fin, et laisse le club vérifier puis cliquer lui-même sur **Envoyer**.

Ce n’est pas un agent : pas d’accès direct aux services internes, pas d’envoi, de réservation, d’approbation ni de message à un tiers. La disponibilité provient uniquement d’Inventory. Côté technique, c’est un module facultatif de Reservation, pas un troisième service. Tester d’abord avec des exemples fictifs en français, darija et mélange des deux. Aucun dossier réel ni échange administratif transmis à un fournisseur externe sans validation préalable.

# Critères de validation et ordre de réalisation

**Avant le code**, l’ADE valide un exemple réel anonymisé de demande, les pièces obligatoires, le délai et le canal de transmission, la gestion d’une réponse partielle, les créneaux de prêt de matériel et le responsable du calendrier externe. Ces points ne sont pas supposés acquis.

**Tests indispensables du pilote**

1. Un club dépose une demande salle + matériel, l’ADE consigne l’accord et tout le lot apparaît dans le calendrier.

2. Deux accords simultanés sur le même terrain : une seule réservation est confirmée. Deux créneaux successifs sans chevauchement restent autorisés.

3. Salle disponible mais stock matériel insuffisant : aucune allocation.

4. Une réponse réseau perdue après succès n’ajoute aucun doublon; une annulation rejouée ne libère qu’une fois.

5. Un club ne lit ni ne modifie les dossiers d’un autre; une passation ne perd pas l’historique.

6. Un blocage externe apparaît dans l’agenda. Une panne d’Inventory n’affiche pas de fausse disponibilité.

7. Sur téléphone, le parcours fonctionne avec le formulaire manuel. Le chatbot n’est pas un prérequis.

**Ensuite :** valider la conception avec l’ADE → figer les transitions, le modèle et le contrat interservices → livrer un parcours manuel complet → tester avec le pilote → décider si le chatbot fait gagner assez de temps pour être ajouté.
