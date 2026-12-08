# ENSET Campus — incrément organisationnel

Le portail public expose seulement les profils publiés et événements approuvés. Les espaces authentifiés sont distincts : Club (ses propres données) et ADE (création de clubs et modération). Les comptes et les données Campus ont leur propre PostgreSQL, isolé d'Inventory. Aucun compte étudiant public.

La publication d'un événement et l'allocation d'une ressource sont deux opérations distinctes. Un événement nécessitant des ressources internes ne peut être publié qu'avec une demande confirmée. La demande suit un workflow ADE ; l'inventaire sérialise les écritures via un verrou SQL global au pilote, vérifie le lot entier et mémorise les résultats par identifiant d'opération. Une coupure laisse l'opération en attente ; l'ADE ou le processus de reprise automatique peut rejouer le même identifiant. Ne pas déployer le profil demo en production.

Prochaines étapes : validation locale avec l'ADE, test de restauration, contrôle de sécurité et préparation d'un profil de déploiement sécurisé. Le portail inclut une galerie modérée, un calendrier mensuel, une recherche simple, un indicateur de recrutement et un rapport ADE par statut. Le suivi interne comprend des notifications non lues, un export CSV agrégé et la reprise automatique des opérations. Les notifications externes et le déploiement réel restent hors de cet incrément.
