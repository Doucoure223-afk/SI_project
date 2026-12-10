# Revue architecturale de la conception initiale

**Statut :** proposition intégrée pour revue de l'encadreur et de l'établissement.
**Périmètre :** analyse, modèles métier et architecture cible; aucun backend, frontend métier ou migration n'a été développé dans cette étape.
**Base :** mission A–O et cahier des charges ENI-ABT version 1.4 présent dans l'espace projet. Le nom du prototype n'est pas utilisé comme produit ni comme domaine métier.

## 1. Résumé exécutif

La conception retient une plateforme institutionnelle pour huit départements/DER, avec un pilote GIT, bâtie comme monolithe modulaire Java/Spring Boot, interface Vue 3/TypeScript, PostgreSQL relationnel et stockage séparé des fichiers. Les clients web et mobile futur partagent la même API et les mêmes règles.

Le dossier contient :

- le catalogue de **102 identifiants d'exigence** et les documents d'acteurs, règles, hypothèses et non-fonctionnels;
- un MCD global et six sous-modèles Merise, un MLD logique et les contraintes du schéma relationnel;
- six diagrammes de classes, les cas d'utilisation demandés, les 17 séquences, huit cycles d'états et six activités;
- les vues d'architecture globale, 3 tiers, composants, déploiement et interactions de modules;
- une matrice de traçabilité, un glossaire et les points d'arbitrage.

**Conclusion :** la proposition est une base cohérente pour une revue de conception et une collecte de décisions. Elle ne doit pas encore être traduite directement en schéma de production : la gouvernance pédagogique, les règles académiques et les responsabilités institutionnelles n'ont pas été fournies ni approuvées.

## 2. Domaines modélisés

| Domaine | Objets principaux proposés | Garanties principales |
|---|---|---|
| Identité et accès | Person, UserAccount, Role, Permission, RoleAssignment, sessions | Identité distincte du rôle; permission contextualisée |
| Organisation/référentiels | Institution, Department, année/période, diplôme, niveau, formation, version de programme | Référentiels séparés des opérations et versions préservées |
| Étudiants/scolarité | StudentProfile, AcademicEnrollment, ClassPlacement, GroupPlacement, CourseEnrollment | Dossier permanent; inscriptions et transferts historisés |
| Enseignement | TeacherProfile, affectations départementales/pédagogiques, offres, UE/modules, évaluations | Multi-département et périmètre pédagogique exprimés |
| Imports | ImportBatch, ImportRow, provenance de révision | Prévisualisation, validation distincte, lignes et anomalies traçables |
| Notes et résultats | Campaign, Submission, GradeEntry, GradeRevision, Deliberation, Decision, Result | Versionnage, séparation validation/délibération/publication |
| Planning | Room, ClassSession, SessionTeacher, TeacherAvailability | Conflits vérifiés au niveau service et sous contrôle transactionnel |
| Demandes/documents | StudentRequest, RequestEvent, RequestMessage, StoredFile, OfficialDocument | Workflow séparé des messages; émission et révocation traçables |
| Services transverses | Notifications, rapports, audit | Notification non-source de vérité; lecture de rapport filtrée |

## 3. Relations et cardinalités structurantes

1. Une personne peut avoir un compte et des profils métier, mais le compte n'est pas le profil étudiant/enseignant.
2. Un dossier étudiant stable possède des inscriptions annuelles; chacune possède des affectations datées à une classe et, si nécessaire, à un groupe.
3. La formation possède des versions de programme; les périodes pédagogiques prévues restent distinctes des semestres d'une année donnée.
4. Une offre réalise un module du programme pour une classe et une période réelles; les enseignants sont affectés à cette offre.
5. Une inscription pédagogique est la base de rattachement aux évaluations et aux notes.
6. Une note contient des révisions; une soumission référence la révision exacte soumise et ne rend pas les résultats publics.
7. Une décision de délibération est consignée pour une version de résultat et une session; une publication rend cette version visible, sans l'écraser.
8. Les demandes possèdent un historique de statut et des messages de correspondance distincts.
9. Le fichier est référencé par un stockage contrôlé; ses empreintes et contrôles d'accès sont liés à la donnée métier.

Les cardinalités Mermaid et associations sont détaillées dans les fichiers MCD et MLD; les cas conditionnels sont également exprimés dans [les contraintes relationnelles](../01-merise/schema-relationnel.md).

## 4. Contraintes métier et d'intégrité centrales

- Matricule étudiant, code de référentiel et référence de document uniques dans leur portée.
- Pas de réutilisation ou écrasement destructif d'une donnée académique officielle.
- Affectations à une classe/groupe historisées et non chevauchantes au sein d'une inscription.
- Un score est compris dans le barème/version applicable; absence/dispense/valeur manquante ont des états explicitement définis.
- Une note importée conserve lot, ligne, opérateur, date et état de vérification; vérification technique et validation pédagogique sont distinctes.
- Une délibération utilise la version de règles applicable et consigne une décision traçable.
- Un étudiant ne consulte que ses données; enseignant et responsables sont limités par rôle, permission et affectation.
- Les chevauchements salle, classe et enseignant sont refusés, y compris lors de requêtes concurrentes.
- Les transitions de demande, campagne, document et résultat sont vérifiées côté serveur.
- Les changements sensibles créent audit et historique; leur rétention, accès et dérogations sont gouvernés.

## 5. Sécurité proposée

- Authentification via Spring Security; secrets stockés sous forme d'empreintes et sessions protégées.
- Autorisation par défaut fermée : rôle/permission + contexte de département, classe, cours, étudiant ou ressource.
- Contrôle dans le backend pour chaque lecture et écriture; l'interface ne sert pas de frontière de sécurité.
- Séparation d'administration technique et métier; privilèges temporaires d'urgence à définir.
- Vérification de l'accès aux pièces et bulletins à chaque téléchargement; clés de stockage non prédictibles.
- Audit des accès/échecs et des opérations de validation, publication, correction, import, émission et révocation.
- Requêtes de vérification d'authenticité limitée au minimum nécessaire; aucune exposition publique du matricule ou de notes.
- Déploiement TLS, base et stockage en réseau privé, secrets hors dépôt et sauvegardes chiffrées.

Cette liste est une orientation de conception, pas un audit de sécurité ni une attestation de conformité.

## 6. Éléments à confirmer avant décision de conception finale

### Bloquants métier

- Noms, organisation et délégation des huit départements/DER et périmètre du pilote.
- Vocabulaire de programme/UE/module/classe/groupe et relation formation-diplôme.
- Règlements de notation, calcul, passage, crédits, absences, rattrapages et compensations, versionnés par formation.
- Responsabilités de saisie, contrôle, validation, jury, approbation, publication et correction.
- Composition, quorum, procès-verbal et règles de vote du jury. Le modèle prévoit l'enregistrement des participants/présences, pas le vote individuel, tant que la procédure n'est pas approuvée.
- Délégations de la Direction générale et du Directeur des études; règles de séparation des fonctions.
- Cycles et SLA des demandes, réclamations, pièces et documents administratifs.
- Qualité réelle des archives historiques et pouvoir de certification des données migrées.

### Arbitrages de périmètre

Le cahier des charges antérieur mentionne admission/eCandidat, inscriptions distantes, paiement, chatbot et archives publiques éventuelles. Le brief A–O ne définit pas suffisamment plusieurs de ces sujets. Ils restent marqués dans `ENI-CDC-*`, sans modèle fonctionnel final.

### Bloquants non fonctionnels

Volumétrie, nombre de connexions simultanées, connectivité, hébergeur, résidence des données, disponibilité, RPO/RTO, délais de restauration, accessibilité et navigateurs supportés.

## 7. Anomalies ou décisions de modélisation à surveiller

1. `program_unit` et `unit_module` doivent toujours appartenir au même programme/UE; une FK simple ne suffit pas à valider cette combinaison. Prévoir FK composite ou service transactionnel renforcé.
2. `course_enrollment` doit être compatible avec l'affectation de classe active et l'offre de cours, à valider transactionnellement.
3. La cohérence entre la classe/période de la délibération et la classe/période de la version de résultat associée devra être imposée transactionnellement.
4. Les dates, statuts et règle de transition des demandes ne sont pas universels : le catalogue commun devra permettre des workflows par type sans élargir les droits.
5. Les règles de suppression/conservation restent des politiques provisoires jusqu'à validation juridique et institutionnelle.
6. Le calcul du résultat doit conserver la version exacte du règlement et des données sources afin d'être reproductible; la seule chaîne `ruleset_version` du MLD devra devenir une FK vers un référentiel versionné avant une mise en œuvre complète.
7. L'outbox et la génération de documents sont des mécanismes proposés d'architecture; leurs garanties de livraison, réessais et idempotence devront être testées.
8. Plusieurs diagrammes MCD sont répartis en sous-modèles; les références inter-domaines sont volontairement déclarées dans un seul sous-modèle de détail. Lire avec le MCD global et le MLD, pas isolément.

## 8. Couverture et validation

La [matrice de traçabilité](matrice-exigences-diagrammes.md) associe chaque groupe d'exigences à des modèles/scénarios. Les obligations transverses sont dans les contraintes et cas d'utilisation. Les exigences à arbitrer gardent une référence aux hypothèses plutôt qu'une simulation de fonctionnalité.

**Contrôles structurels réalisés lors de la finalisation :** unicité des identifiants d'exigences, cohérence des décomptes de scénarios/états/activités, liens relatifs entre fichiers et paires de marqueurs des diagrammes. Le rendu visuel et les tests métier avec des utilisateurs de l'ENI-ABT restent à effectuer.

## 9. Recommandations de suite

1. Présenter cette proposition à l'encadreur et recueillir la validation des choix métier listés.
2. Organiser des ateliers courts avec Scolarité, Direction des études, chefs de département, enseignants, Secrétariat général et étudiants.
3. Remplacer les hypothèses par des décisions datées, responsables et versions de règlement.
4. Revoir les cardinalités/contraintes MCD et MLD après ces décisions; faire valider par un DBA et un responsable sécurité.
5. Définir jeux de données fictifs, scénarios de recette et objectifs non fonctionnels mesurables.
6. Après approbation des modèles seulement, transformer le MLD validé en schéma physique/migrations et développer par incréments, sans abandonner l'audit ni la provenance.
