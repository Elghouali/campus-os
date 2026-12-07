# Overview fonctionnel

**Conception de référence · v1 à valider avant développement**

Une plateforme interne pour déposer et suivre les demandes de salles, de terrain et de matériel des clubs de l’ENSET. **Le club dépose, l’ADE traite, l’administration décide hors plateforme.** L’ADE consigne la réponse; l’application ne confirme la réservation qu’après contrôle des disponibilités.

Le choix retenu : **un dépôt Git, deux services Spring Boot déployables indépendamment, une seule interface web.** Le chatbot de saisie est une évolution optionnelle, après validation du parcours manuel. Ce dossier regroupe et remplace les brouillons fonctionnel et technique précédents pour les décisions qu’il précise.

# Overview pour le parrain du parascolaire

**Problème à vérifier au démarrage.** Le circuit existe déjà : les clubs passent par l’ADE, puis l’ADE échange avec l’administration. La proposition ne change pas qui décide. Elle donne au club un point unique pour déposer sa demande et voir sa réponse, et à l’ADE un registre commun pour suivre les dossiers et les créneaux.

**Exemple à montrer en une minute.** Pour un kickoff, le président ouvre le tableau de disponibilité, choisit un créneau, puis demande une salle et deux micros dans un seul formulaire. L’ADE transmet par le canal habituel et saisit le retour. Le club voit ensuite le statut et le créneau confirmé, ou un motif s’il faut proposer une autre solution.

**Demande au parrain.** Valider le principe d’un pilote limité, identifier le référent ADE et le responsable du calendrier des ressources, puis choisir deux clubs volontaires et un petit inventaire test. Il ne s’agit ni de remplacer le circuit administratif, ni de demander un déploiement général.

**Comment juger le pilote.** Relever au démarrage puis pendant le pilote le délai entre dépôt et réponse, les relances nécessaires pour connaître le statut, les dossiers retournés faute d’information et les conflits de créneau. Ne pas promettre de gains chiffrés avant de les mesurer. Pour poursuivre, vérifier que les deux clubs et l’ADE peuvent finir le parcours sans ambiguïté et que les scénarios de double réservation passent.

# Périmètre et acteurs

| Acteur | Accès et responsabilités |
| --- | --- |
| Club | Un seul représentant actif, généralement le président ou un délégué. Il dépose, suit et corrige les demandes de son club; il peut retirer celles qui n’ont pas été transmises. |
| ADE | Un seul référent actif au pilote. Il voit toutes les demandes, demande des corrections, transmet, consigne les réponses, suit les conflits et les annulations, tient le catalogue et les blocages à jour et gère les accès des représentants de clubs. |
| Administration | Aucun compte ni écran. Elle reçoit la demande via le canal existant et rend sa décision à l’ADE. |

Les comptes sont nominatifs, sans inscription publique ni mot de passe partagé. En cas de passation, désactiver l’ancien compte et ses sessions, puis activer le nouveau. Les demandes appartiennent au club; l’auteur historique ne change pas. Le remplacement du référent ADE relève du responsable technique habilité, sans troisième rôle dans l’interface.

**Pilote proposé :** deux clubs, une salle, un terrain, deux types de matériel. Pas de site public, de gestion des adhérents, de réservation en libre-service pour tous les étudiants, d’envoi automatique à l’administration ni de pièce jointe en v1, sauf exigence confirmée de l’ADE.

# Parcours et règles métier

1. Le représentant renseigne le titre, le motif, la date, le créneau et le lot demandé. Exemple : « Kickoff Robotique, jeudi 16 h–18 h, salle B + 1 projecteur + 2 micros ». Un match suit le même parcours avec le terrain.

2. L’ADE vérifie le dossier, le renvoie pour correction si nécessaire, puis note sa transmission à l’administration par le canal existant.

3. L’ADE consigne l’accord, le refus ou l’alternative. **L’accord externe est une trace administrative, pas une allocation de ressources.** En cas de refus, le club voit un motif. Si l’administration propose un changement ou un accord partiel, le club soumet une demande corrigée, liée à la précédente; aucune substitution n’est confirmée à son insu.

4. Après un accord, le système vérifie et confirme **le lot entier ou rien**. Un conflit reste à traiter par l’ADE. Une demande simplement soumise ou transmise ne bloque pas de créneau.

| État | Action suivante |
| --- | --- |
| Soumise | L’ADE demande une correction ou transmet. Le club peut retirer. |
| À corriger | Le club modifie et soumet à nouveau, ou retire. |
| Transmise | L’ADE consigne la réponse. Le club ne modifie plus la demande. |
| Refusée / À reformuler | Le motif est visible. Une reformulation passe par une nouvelle demande liée. |
| Confirmation en cours | Le dossier est figé. Le système vérifie le résultat, même en cas de coupure. |
| À résoudre | Accord externe conservé, mais conflit réel : l’ADE clarifie avec le club ou l’administration avant de relancer. |
| Confirmée | Le calendrier affiche l’occupation. Une annulation passe par l’ADE et libère les ressources après confirmation de la libération. |
| Annulation en cours / Annulée | Pendant la reprise technique, l’occupation peut encore être active; une fois libérée, l’historique reste consultable. |

**Disponibilité.** Une salle ou un terrain est exclusif sur un créneau. Pour le matériel, on compte la quantité maximale utilisée simultanément; un prêt ne réduit pas le stock physique. Les cours, la maintenance et les événements hors plateforme sont des blocages saisis par l’ADE. Les créneaux 14 h–16 h et 16 h–18 h ne se chevauchent pas. En v1, toutes les ressources d’une demande partagent un créneau; si le retrait et la restitution du matériel diffèrent dans les demandes réelles, valider un créneau par ligne avant de figer le modèle. Affichage à l’heure de Casablanca.

# Interfaces du pilote

| Écran | Contenu principal |
| --- | --- |
| Mes demandes | Statuts, historique, motif visible, correction ou retrait selon l’état. |
| Nouvelle demande | Motif, créneau, ressources, quantités et aperçu des disponibilités. Le formulaire manuel est toujours accessible. |
| Tableau de disponibilité global | Accueil commun après connexion pour les clubs et l’ADE. Liste de toutes les salles du catalogue et statut pour la date et le créneau sélectionnés : disponible, occupée ou indisponible. Filtres par date et heure, et vue agenda par salle. Le club ne voit ni le nom du club qui occupe la salle, ni son motif. En cas de panne, afficher « non vérifiée »; tant que les occupations externes ne sont pas synchronisées, indiquer que la disponibilité est indicative. |
| Tableau ADE | Dossiers à examiner, à transmettre, en attente de retour et en conflit; enregistrement de la décision et des annulations. |
| Ressources et accès | Catalogue, quantités, indisponibilités, blocages externes et représentants de clubs. |
