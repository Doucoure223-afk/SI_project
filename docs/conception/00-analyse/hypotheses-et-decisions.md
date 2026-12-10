# Hypothèses, décisions et arbitrages

## Décisions d'architecture issues du brief

| ID | Décision proposée | Origine | Conséquence |
|---|---|---|---|
| DEC-ARCH-01 | Application web Vue 3 + TypeScript, backend Java + Spring Boot, PostgreSQL | Architecture retenue dans le brief et le cahier 1.4 | Les diagrammes décrivent une API REST et un stockage relationnel |
| DEC-ARCH-02 | Monolithe modulaire, architecture trois tiers | Explicite | Déploiement applicatif unifié, frontières de domaines internes |
| DEC-ARCH-03 | Fichiers dans un stockage documentaire séparé de la base transactionnelle | Explicite | La base conserve métadonnées, références, statuts et contrôles d'accès |
| DEC-ARCH-04 | Pilote GIT, architecture paramétrée pour huit départements | Explicite, nomenclature à vérifier | Département est un périmètre de données, pas une copie de base |
| DEC-ARCH-05 | Une API métier unique doit servir le web puis le mobile | Explicite | Aucun moteur métier mobile autonome |
| DEC-DATA-01 | Historique de notes append-only par versions et lots d'import traçables | Dérivé de l'interdiction d'écrasement et des exigences de provenance | Exige transactions, audit et règles de correction |
| DEC-SEC-01 | RBAC complété par contrôle de contexte/périmètre; refus par défaut | Explicite et nécessaire à l'isolation multi-département | Vérifications serveur et journalisation |
| DEC-TIME-01 | Les conflits d'horaires sont protégés par validations serveur et, pour les ressources pertinentes, contraintes PostgreSQL d'exclusion | Explicite, proposition technique | Extension `btree_gist` possible; validation du moteur et du schéma lors de l'implémentation |

## Hypothèses de modélisation à valider

| ID | Hypothèse provisoire | Risque si elle est fausse |
|---|---|---|
| HYP-01 | Une personne physique est la racine commune d'un profil étudiant, enseignant ou autre. | Doublons d'identité si l'établissement tient plusieurs référentiels étanches |
| HYP-02 | Une année académique a une ou plusieurs périodes/semestres; leur calendrier peut varier selon formation. | Modèle de calendrier ou de résultats incorrect |
| HYP-03 | L'offre d'enseignement est l'instance d'un module/version de programme pour une année, une classe, une période et un département. | Mauvaise attribution des notes/historiques si les cours sont gérés autrement |
| HYP-04 | Une inscription pédagogique matérialise les unités/cours suivis individuellement par un étudiant. | Un excès de données si les inscriptions sont uniquement collectives |
| HYP-05 | Un résultat est une photographie versionnée d'une période par étudiant après délibération. | Confusion entre état calculé et décision souveraine du jury |
| HYP-06 | Les pièces et bulletins sont stockés sous forme de blobs protégés; PostgreSQL ne conserve pas le contenu lourd. | Choix d'exploitation/coût différent |
| HYP-07 | Le numéro de document et le code de vérification sont générés sans exposer de données personnelles. | Vérification insuffisante ou énumération de documents |
| HYP-08 | Les notifications sont une livraison asynchrone d'événements métier et ne constituent jamais la source de vérité. | Perte de notifications si le besoin exige une garantie particulière |
| HYP-09 | Un compte peut avoir plusieurs affectations de rôles, datées et limitées à un périmètre. | Le modèle devra être adapté si un annuaire externe impose un autre cycle de vie |
| HYP-10 | La correction après publication est une nouvelle version et demande une approbation distincte. | Workflow ou autorité décisionnaire mal représentés |
| HYP-11 | Un étudiant a au plus une inscription annuelle par année académique. | La contrainte `UQ(student_profile_id, academic_year_id)` doit être élargie si les doubles cursus/réinscriptions parallèles existent |
| HYP-12 | Les codes de classe sont uniques au niveau établissement dans une année; les codes de salles sont uniques dans tout l'établissement. | Unicités à ajuster si les codes sont locaux au département |

## Arbitrages indispensables

Les décisions suivantes sont bloquantes pour une conception métier finale ou la recette; la proposition est de les faire examiner par l'encadreur puis par les services compétents.

1. **Périmètre cible :** confirmer admissions en ligne/eCandidat, réinscription distante, paiements, chatbot, anciens étudiants et publication publique. Le cahier 1.4 les mentionne, mais le brief A–O ne les détaille pas tous.
2. **Organisation :** valider dénominations officielles des huit départements/DER, structures et responsables du pilote GIT.
3. **Vocabulaire :** valider les relations entre filière, formation, diplôme, cycle, niveau, classe, cohorte, groupe, UE, module, matière et cours; confirmer doubles cursus et unicité des codes.
4. **Règlement pédagogique :** obtenir les barèmes, coefficients, pondérations, règles d'arrondi, crédits, absences, rattrapages, compensations, capitalisation et progression, par formation et version.
5. **Gouvernance des notes :** préciser l'autorité pour ouvrir/réouvrir/fermer, vérifier, valider, délibérer, approuver, publier et corriger; prévoir séparation des fonctions et traces de décision.
6. **Jury :** composition, quorum, décisions, vote, procès-verbal, délégation et statut légal de la délibération.
7. **Données historiques :** échantillons anonymisés des fichiers, qualité des identifiants, correspondance sans matricule, procédure de validation et responsabilité juridique.
8. **Demandes/documentation :** responsables, délais, pièces requises, signatures, numérotation, révocation, authenticité et réclamations.
9. **Conservation et vie privée :** calendrier de conservation, archives légales, accès des anciens, correction, export, anonymisation et droits des personnes selon règles applicables au Mali.
10. **Non-fonctionnel :** effectifs, utilisateurs simultanés, connectivité, hébergement, disponibilité, RPO/RTO, délais de restauration, accessibilité et navigateurs.
11. **Paiement/intégrations :** prestataire autorisé, confirmation serveur, rapprochement, remboursement, protection des secrets et traitement des indisponibilités.
12. **Notifications :** canaux, opt-in, données exposées, délais et politiques de réessai.

## Décisions à enregistrer lors des ateliers

Pour chaque arbitrage, documenter : identifiant, décision, autorité approbatrice, date, options rejetées, impact sur exigences/modèles, version de règlement concernée et date d'effet. Ne pas modifier rétroactivement les règles utilisées pour des résultats déjà délibérés.
