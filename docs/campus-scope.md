# ENSET Campus — incrément organisationnel

Le portail public expose seulement les profils publiés et événements approuvés. Les espaces authentifiés sont distincts : Club (ses propres données) et ADE (création de clubs et modération). Les comptes et les données Campus ont leur propre PostgreSQL, isolé d'Inventory. Aucun compte étudiant public.

La publication d'un événement et l'allocation d'une ressource sont deux opérations distinctes. Dans cet incrément, seuls les événements ne nécessitant pas de réservation interne doivent être publiés : aucun contrôle de réservation n'est encore implémenté. Ne pas déployer le profil demo en production.

Prochaines étapes : création et suivi des demandes, workflow ADE, verrouillage des ressources et opérations idempotentes, calendrier, notifications, sauvegardes et durcissement. Les images, galeries, recrutement avancé et reporting ne sont pas inclus ici.
