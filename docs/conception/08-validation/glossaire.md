# Glossaire

| Terme | Sens retenu dans la conception | À confirmer |
|---|---|---|
| Personne | Individu physique identifié indépendamment de ses comptes ou fonctions | Identifiants institutionnels acceptés |
| Compte utilisateur | Identité d'authentification liée à une personne ou, exceptionnellement, à un compte technique | Utilisateurs externes, comptes de service |
| Rôle | Ensemble nommé de permissions; n'est pas une personne ni une donnée métier | Catalogue officiel des rôles |
| Permission | Autorisation sur une action et une ressource | Granularité des opérations |
| Portée / périmètre | Département, cohorte/classe, cours, étudiant ou ressource sur lesquels la permission peut s'appliquer | Matrice d'accès définitive |
| RBAC | Contrôle d'accès basé sur les rôles | Règles d'attribution |
| ABAC | Contrôle basé sur des attributs de sujet, ressource et contexte | Attributs obligatoires |
| Étudiant | Profil institutionnel stable rattaché à une personne et portant un matricule | Statuts administratifs officiels |
| Ancien étudiant | Étudiant dont le parcours actif est terminé; dossier historique conservé selon règle | Critère de statut et accès |
| Inscription annuelle | Participation administrative d'un étudiant pour une année académique | Démarches et pièces |
| Affectation de classe | Association datée entre une inscription annuelle et une classe | Règles de transfert |
| Inscription pédagogique | Association entre inscription annuelle et offre de cours suivie | Gestion des dispenses/rattrapages |
| Département / DER | Unité organisationnelle portant formations et responsabilités | Noms et hiérarchie des huit unités |
| Formation / filière | Parcours conduisant à un diplôme dans une organisation donnée | Terminologie ENI-ABT |
| Version de programme | Référentiel pédagogique valable pour une cohorte/période d'effet | Mécanisme de réforme |
| Période de programme | Position pédagogique abstraite (ex. semestre 1) dans une version de programme | Calendrier et nomenclature |
| Période académique | Intervalle réel d'une année donnée (ex. semestre d'une année universitaire) | Dates et calendrier officiel |
| UE / unité d'enseignement | Regroupement pédagogique d'un ou plusieurs modules | Structure locale réelle |
| Module / matière | Élément pédagogique enseigné et évalué | Terminologie et granularité |
| Offre de cours | Réalisation annuelle d'un module du programme pour une classe et une période | Groupes et co-enseignement |
| Évaluation | Examen, devoir, TP, contrôle continu ou rattrapage mesuré dans une offre | Barèmes |
| Campagne de saisie | Fenêtre contrôlée de dépôt de notes pour des évaluations et offres définies | Autorité et calendrier |
| Note | Valeur d'évaluation pour une inscription pédagogique; toute valeur publiée a une chaîne de versions | Valeurs absentes et statuts spéciaux |
| Délibération | Session institutionnelle durant laquelle une instance arrête des décisions | Composition et valeur juridique |
| Résultat | Snapshot calculé/décidé pour un étudiant et une période selon une version de règles | Publication semestrielle/annuelle |
| Provenance | Origine d'une donnée (saisie, import, correction), liée à l'auteur et aux preuves | Durées et pièces sources |
| Demande | Requête administrative de l'étudiant avec statut et journal d'événements | Catalogue des types |
| Réclamation | Procédure distincte contestation; ne modifie pas directement la note | Délais et service compétent |
| Document officiel | Pièce émise par une autorité, numérotée, vérifiable, révocable et historisée | Modèles et signatures |
| MLD | Modèle logique relationnel issu du MCD, indépendant des détails physiques PostgreSQL | — |
| MCD | Modèle conceptuel des entités et associations métier (Merise), non SQL | — |
| Monolithe modulaire | Application unique déployable avec frontières de domaines internes explicites | Découpage de packages |
| Outbox | Enregistrement transactionnel d'événements à livrer de manière fiable et idempotente | Technologie d'exécution |
| Source de vérité | Système/propriétaire autorisé pour une donnée; les vues/cache ne remplacent pas le maître | Gouvernance des données |
