# Étape 2 — Extraction et classification des exigences

**Projet :** Système d'information institutionnel de l'ENI-ABT
**Version :** 0.2, exigences extraites pour validation
**Statut :** document de travail; aucune règle académique locale n'est présumée validée
**Périmètre :** catalogue canonique des exigences, complété par les livrables d'acteurs, règles, modèles et architecture dans les autres dossiers de conception.

## 1. Sources et méthode

- **M-A à M-O :** mission de conception fournie par le demandeur.
- **CDC-1.4 :** cahier des charges ENI-ABT version 1.4 présent dans les documents du projet; utilisé pour repérer les sujets déjà demandés mais non explicitement repris dans les modules A à O de la mission.
- **État du code :** le backend et le frontend racine sont des squelettes techniques. Aucun modèle métier, schéma SQL, migration ou API métier n'a été trouvé; aucune exigence ci-dessous n'est considérée comme déjà implémentée.

Chaque exigence possède un identifiant unique dans ce document. Les mentions « explicite » et « contrainte explicite » décrivent le niveau d'engagement exprimé dans les sources, pas une validation officielle par l'ENI-ABT. Aucune priorité Must/Should/Could n'est attribuée ici afin de ne pas transformer une décision de planification en besoin métier.

## 2. Exigences fonctionnelles

### 2.1 Cadrage et déploiement

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-CTX-001 | Le système doit couvrir les activités institutionnelles des huit départements/DER dans sa conception cible. | M-2 | Explicite, nombre et appellation à confirmer |
| ENI-CTX-002 | Le premier déploiement doit être limité au département Génie Informatique et Télécommunications (GIT). | M-2 | Explicite |
| ENI-CTX-003 | L'ajout d'autres départements doit se faire par configuration des structures et programmes, sans dupliquer l'application ni reconstruire la base. | M-2 | Contrainte explicite |
| ENI-CTX-004 | Les espaces et fonctions accessibles doivent dépendre du profil et des responsabilités autorisées de l'utilisateur. | M-2 | Explicite |

### 2.2 Identité, comptes et autorisations

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-IAM-001 | Le système doit gérer les personnes et les comptes utilisateur qui leur sont associés. | M-A | Explicite |
| ENI-IAM-002 | Le système doit assurer l'authentification, la gestion des sessions, l'historique des connexions et la réinitialisation des mots de passe. | M-A | Explicite |
| ENI-IAM-003 | Un compte doit pouvoir être activé et désactivé selon les autorisations. | M-A | Explicite |
| ENI-IAM-004 | Le système doit distinguer rôles et permissions; une permission n'est pas déduite automatiquement du seul intitulé hiérarchique d'un rôle. | M-A, M-L | Contrainte explicite |
| ENI-IAM-005 | La décision d'accès doit considérer le rôle, la permission demandée et le périmètre pertinent (département, cohorte/classe, cours/module et responsabilité). | M-A | Explicite |
| ENI-IAM-006 | Un enseignant intervenant dans plusieurs départements ne doit accéder qu'aux enseignements, classes et étudiants qui lui sont affectés. | M-A, M-E | Contrainte explicite |
| ENI-IAM-007 | Un chef de département ne doit pas accéder librement aux données métier d'un autre département. | M-A, M-K | Contrainte explicite |
| ENI-IAM-008 | Les opérations sensibles doivent être journalisées. | M-A, M-O | Explicite |
| ENI-IAM-009 | Le contrôle d'accès doit étudier une combinaison de RBAC (rôles) et d'ABAC (attributs/contexte). | M-A | Choix de conception demandé, modèle à préciser |

### 2.3 Organisation et référentiels académiques

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-REF-001 | Le référentiel doit représenter l'établissement et ses départements/DER. | M-B | Explicite |
| ENI-REF-002 | Le référentiel doit représenter filières/formations, diplômes, cycles et niveaux d'études. | M-B | Explicite |
| ENI-REF-003 | Le référentiel doit représenter années académiques, semestres, classes/cohortes et groupes. | M-B | Explicite |
| ENI-REF-004 | Le référentiel pédagogique doit représenter unités d'enseignement, modules et matières, avec crédits et coefficients lorsque applicables. | M-B | Explicite; vocabulaire et liens à valider |
| ENI-REF-005 | Les programmes pédagogiques doivent être versionnés/historisés; un changement futur ne doit pas réécrire les règles ou résultats des promotions passées. | M-B | Contrainte explicite |

### 2.4 Dossiers étudiants et inscriptions

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-STU-001 | Chaque étudiant doit disposer d'un dossier numérique permanent et d'un matricule institutionnel unique. | M-C | Explicite |
| ENI-STU-002 | Le dossier doit gérer les informations personnelles, coordonnées, photo et documents administratifs. | M-C | Explicite |
| ENI-STU-003 | Le dossier doit conserver l'historique des inscriptions, changements de classe, formations suivies et parcours académique. | M-C | Explicite |
| ENI-STU-004 | Le système doit distinguer le dossier/personne, l'inscription annuelle et l'inscription pédagogique. | M-C | Contrainte explicite; frontière personne/étudiant à concevoir |
| ENI-STU-005 | Le passage d'un cycle/niveau à un autre (ex. Licence 3 vers Master 1) doit conserver le dossier permanent du même étudiant. | M-C | Explicite |
| ENI-STU-006 | Le statut étudiant/ancien étudiant doit être représenté sans effacer le parcours historique. | M-C | Explicite |

### 2.5 Importation et provenance des données historiques

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-IMP-001 | Le système doit permettre l'import de listes historiques d'étudiants. | M-D | Explicite |
| ENI-IMP-002 | Le système doit permettre l'import de notes depuis des fichiers Excel. | M-D | Explicite |
| ENI-IMP-003 | Le système doit permettre l'import de fichiers Word structurés lorsque leur format permet un traitement fiable. | M-D | Explicite sous condition de format |
| ENI-IMP-004 | L'utilisateur doit pouvoir coller des colonnes de notes et importer plusieurs étudiants en lot. | M-D | Explicite |
| ENI-IMP-005 | Le système doit tenter l'appariement des données avec les matricules et signaler les correspondances incertaines. | M-D | Explicite; règle de résolution à valider |
| ENI-IMP-006 | Le système doit détecter les doublons, champs manquants et incohérences avant l'intégration. | M-D | Explicite |
| ENI-IMP-007 | Les données préparées doivent être prévisualisables avant validation de l'import. | M-D | Explicite |
| ENI-IMP-008 | Chaque import doit produire un rapport des lignes traitées, acceptées, rejetées et des anomalies détectées. | M-D | Explicite |
| ENI-IMP-009 | La provenance doit conserver au minimum le fichier source, l'opérateur, la date, le type d'import, les lignes, les anomalies et l'état de validation. | M-D | Explicite |
| ENI-IMP-010 | Une note historique importée doit être reliée à l'historique académique, tout en conservant sa provenance et son état de vérification. | M-D | Explicite |
| ENI-IMP-011 | Une donnée historique non vérifiée ne doit pas être présentée comme officiellement certifiée. | M-D | Contrainte explicite |

### 2.6 Dossiers enseignants et affectations

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-TEA-001 | Le système doit gérer les dossiers et comptes enseignants. | M-E | Explicite |
| ENI-TEA-002 | Le système doit gérer les affectations départementales et pédagogiques des enseignants. | M-E | Explicite |
| ENI-TEA-003 | Les affectations doivent relier les enseignants aux modules/cours et aux classes pertinentes. | M-E, M-F | Explicite |
| ENI-TEA-004 | Le système doit conserver l'historique des enseignements et gérer les disponibilités. | M-E, M-H | Explicite |
| ENI-TEA-005 | Un enseignant peut intervenir dans plusieurs classes et départements; les vues personnelles doivent refléter uniquement ses affectations autorisées. | M-E, M-H | Explicite |

### 2.7 Évaluations, notes, campagnes et délibérations

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-GRD-001 | Le système doit représenter les évaluations (examens, devoirs, travaux pratiques, contrôle continu et rattrapages). | M-F | Explicite |
| ENI-GRD-002 | Les échelles/barèmes, coefficients et pondérations doivent être configurables selon la formation ou le règlement applicable. | M-F, M-G | Explicite; règles exactes à fournir |
| ENI-GRD-003 | Un responsable habilité doit pouvoir affecter un enseignant à un module et ouvrir une campagne de saisie avec une échéance. | M-F | Explicite |
| ENI-GRD-004 | L'accès à la saisie des notes doit être limité aux enseignants affectés et à leurs étudiants autorisés. | M-F, M-A | Contrainte explicite |
| ENI-GRD-005 | L'enseignant doit pouvoir enregistrer ses notes en brouillon puis les soumettre. | M-F | Explicite |
| ENI-GRD-006 | À l'expiration de la campagne, la saisie/modification doit être bloquée selon la règle configurée. | M-F | Explicite; fuseau, relance et cas exceptionnels à préciser |
| ENI-GRD-007 | Une réouverture après échéance doit être une exception autorisée par le responsable compétent et traçable. | M-F | Explicite; autorité et workflow à valider |
| ENI-GRD-008 | Les notes soumises doivent suivre une vérification/validation avant leur transmission au processus de délibération. | M-F | Explicite; valideurs à confirmer |
| ENI-GRD-009 | Les résultats ne doivent être publiés qu'après validation officielle selon la procédure autorisée. | M-F, M-G | Contrainte explicite |
| ENI-GRD-010 | Toute correction après publication doit conserver ancienne et nouvelle valeurs, auteur, date, motif, autorisation et référence à la version précédente. | M-F | Contrainte explicite; interdiction d'écrasement silencieux |
| ENI-GRD-011 | Les réclamations de notes ne doivent jamais modifier directement une note officielle. | M-J | Contrainte explicite |

### 2.8 Calcul des résultats et documents de résultats

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-RES-001 | Le système doit calculer les moyennes, coefficients, crédits et décisions selon des règles configurées et versionnées. | M-G | Explicite; formules et règlements à valider |
| ENI-RES-002 | Les règles de calcul ne doivent pas être supposées identiques pour toutes les formations. | M-G | Contrainte explicite |
| ENI-RES-003 | Les résultats semestriels et annuels et décisions de jury doivent être représentables. | M-G | Explicite |
| ENI-RES-004 | Après validation des résultats, le système doit pouvoir produire bulletins, relevés et attestations de résultats. | M-G | Explicite |
| ENI-RES-005 | Chaque document officiel doit porter une référence, une date d'émission, un statut et une trace de délivrance. | M-G, M-M | Explicite |
| ENI-RES-006 | Les anciens étudiants autorisés doivent pouvoir retrouver leurs relevés et documents de résultats conservés. | M-G | Explicite |

### 2.9 Emplois du temps, salles et séances

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-TIM-001 | Le système doit gérer salles, capacités, disponibilités et créneaux horaires. | M-H | Explicite |
| ENI-TIM-002 | Le système doit représenter les séances et leurs affectations à un enseignant, une classe et une salle. | M-H | Explicite |
| ENI-TIM-003 | Les emplois du temps doivent être consultables par semaine et par profil, avec historique des modifications. | M-H | Explicite |
| ENI-TIM-004 | Le système doit empêcher qu'un même enseignant soit affecté à deux séances simultanées. | M-H | Contrainte explicite |
| ENI-TIM-005 | Le système doit empêcher qu'une même salle accueille deux séances simultanées. | M-H | Contrainte explicite |
| ENI-TIM-006 | Le système doit empêcher qu'une même classe/cohorte ait deux cours simultanés. | M-H | Contrainte explicite |
| ENI-TIM-007 | Les conflits doivent être vérifiés côté serveur et, lorsque le modèle le permet, protégés par une contrainte de persistance. | M-H | Contrainte explicite |
| ENI-TIM-008 | Le chef de département doit pouvoir consulter les salles disponibles pour un jour et un créneau donnés. | M-H, M-K | Explicite |

### 2.10 Portail étudiant et demandes

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-PORT-001 | L'étudiant doit consulter son profil, ses inscriptions, son emploi du temps, ses annonces et les résultats officiellement publiés qui le concernent. | M-I | Explicite |
| ENI-PORT-002 | L'étudiant doit pouvoir consulter/télécharger les bulletins et relevés auxquels il est autorisé. | M-I | Explicite |
| ENI-PORT-003 | L'étudiant doit pouvoir demander relevé, attestation, certificat de fréquentation et absence, et suivre le traitement. | M-I | Explicite |
| ENI-PORT-004 | L'étudiant doit pouvoir déposer une réclamation administrative ou liée à une note et consulter les réponses. | M-I | Explicite |
| ENI-PORT-005 | Un étudiant ne doit jamais pouvoir consulter le dossier ou les notes d'un autre étudiant. | M-I | Contrainte explicite |
| ENI-REQ-001 | Une demande doit avoir un identifiant, un demandeur, un type, un service/responsable, une description, des dates, un statut, des pièces facultatives, des réponses et un historique. | M-J | Explicite |
| ENI-REQ-002 | Le système doit prendre en charge les états proposés du cycle de demande et conserver l'historique des transitions. | M-J | Explicite; transitions autorisées à valider |
| ENI-REQ-003 | Une réclamation de note doit suivre un processus distinct d'une demande administrative et ne peut pas altérer directement le résultat officiel. | M-J | Contrainte explicite |

### 2.11 Espaces de travail et documents administratifs

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-DEPT-001 | Le chef de département doit pouvoir gérer, dans son périmètre, enseignants, affectations, classes, évaluations et campagnes de saisie. | M-K | Explicite; responsabilités exactes à valider |
| ENI-DEPT-002 | Le chef de département doit pouvoir suivre les notes, validations, délibérations, bulletins, emplois du temps, salles, demandes et rapports départementaux selon habilitation. | M-K | Explicite; délégations à confirmer |
| ENI-DIR-001 | Le Directeur des études doit disposer d'une vision académique transversale et coordonner les activités selon ses habilitations. | M-L | Explicite |
| ENI-DIR-002 | La Direction générale doit disposer d'une vision institutionnelle limitée aux permissions accordées; aucun droit n'est implicite du fait de la hiérarchie. | M-L | Contrainte explicite |
| ENI-DOC-001 | Le Secrétariat général doit pouvoir gérer les demandes de documents administratifs et vérifier les dossiers. | M-M | Explicite |
| ENI-DOC-002 | Les documents doivent être générés, validés par les personnes habilitées, numérotés et inscrits dans un historique de délivrance. | M-M | Explicite |
| ENI-DOC-003 | Un document émis doit pouvoir être révoqué en cas d'erreur et son authenticité doit pouvoir être vérifiée. | M-M | Explicite; méthode de révocation/vérification à définir |

### 2.12 Mobilité, API, audit et historisation

| ID | Exigence | Source | Statut |
|---|---|---|---|
| ENI-MOB-001 | Le système doit exposer une API partagée permettant à une application mobile future d'utiliser les mêmes règles métier et autorisations. | M-N | Explicite |
| ENI-MOB-002 | Depuis un mobile, étudiants et enseignants doivent pouvoir accéder aux informations autorisées, emplois du temps, résultats publiés, demandes et notifications. | M-N | Explicite |
| ENI-AUD-001 | Le système doit conserver l'historique des modifications, connexions, validations, publications et imports. | M-O | Explicite |
| ENI-AUD-002 | Les actions sensibles et les versions importantes des données doivent être traçables. | M-O | Explicite |
| ENI-AUD-003 | Les données personnelles, notes, pièces administratives et documents officiels doivent être protégés selon le moindre privilège. | M-O | Contrainte explicite |

## 3. Exigences non fonctionnelles et contraintes transversales

| ID | Exigence | Source | Classification |
|---|---|---|---|
| ENI-NFR-ARC-001 | L'application doit être organisée en architecture trois tiers : présentation, logique métier et données. | M-3 | Architecture imposée |
| ENI-NFR-ARC-002 | Le backend doit être un monolithe modulaire à domaines séparés; les microservices sont hors du choix initial. | M-2, M-3 | Contrainte d'architecture |
| ENI-NFR-API-001 | Les interfaces web et mobile doivent appeler le backend central; les règles métier ne doivent pas être dupliquées dans un client mobile. | M-3, M-N | Architecture/API |
| ENI-NFR-SEC-001 | Les autorisations doivent être vérifiées sur le backend, selon utilisateur, action et périmètre; le moindre privilège s'applique. | M-A, M-O | Sécurité |
| ENI-NFR-DATA-001 | La base doit être relationnelle, normalisée selon les besoins, et protéger l'intégrité par contraintes et transactions. | M-3 | Données |
| ENI-NFR-DATA-002 | Le système doit permettre les migrations de schéma et l'historisation des données importantes. | M-3, M-O | Évolutivité et traçabilité |
| ENI-NFR-DOC-001 | Les fichiers (photos, pièces, bulletins PDF et documents) doivent être stockés séparément de la base transactionnelle, avec leurs métadonnées et contrôles d'accès associés. | M-3 | Stockage/confidentialité |
| ENI-NFR-UX-001 | L'interface web doit être responsive et utilisable sur ordinateur et smartphone. | M-3 | Ergonomie |
| ENI-NFR-MOB-001 | Une application mobile native/dédiée est une évolution ultérieure; elle ne doit pas créer un second moteur métier. | M-3, M-N | Évolutivité |
| ENI-NFR-SEC-002 | Les données personnelles, pédagogiques et documentaires doivent être protégées contre les accès hors périmètre. | M-A, M-I, M-O | Confidentialité |
| ENI-NFR-OPS-001 | La performance, la disponibilité, les délais de sauvegarde/restauration et la capacité attendue ne sont pas chiffrés dans la mission. | M-3, M-O | Exigence à quantifier avant recette |

## 4. Exigences déjà présentes dans le cahier des charges, à confirmer dans le périmètre A–O

Ces exigences proviennent du cahier des charges version 1.4; elles ne sont pas aussi détaillées dans les modules A à O de la mission. Elles sont listées séparément pour éviter de les intégrer ou de les supprimer sans décision.

| ID | Exigence source à confirmer | Correspondance probable | Décision nécessaire |
|---|---|---|---|
| ENI-CDC-001 | Candidatures et admissions en ligne avec liaison ou import eCandidat. | Dossier étudiant, import, secrétariat | Confirmer si l'admission fait partie du SI cible ou reste portée par eCandidat. |
| ENI-CDC-002 | Inscription/réinscription en ligne et suivi de pièces. | Étudiant, dossier, demandes | Définir les étapes, responsables et conditions de validation. |
| ENI-CDC-003 | Paiement à distance, reçus, rapprochement, remboursements et contrôle serveur du prestataire. | Cahier 1.4, absent des modules A–O | Confirmer le périmètre financier et le prestataire/localisation autorisés. |
| ENI-CDC-004 | Chatbot public de procédures sur corpus institutionnel approuvé. | Cahier 1.4, absent des modules A–O | Confirmer si ce service fait partie de la conception actuelle, avec quelles limites. |
| ENI-CDC-005 | Archives des anciens étudiants et vérification de diplômes à divulgation minimale. | M-C, M-G, M-M, partiellement couvert | Confirmer calendrier de conservation, preuve acceptable et procédure de vérification. |
| ENI-CDC-006 | Publication publique éventuelle des résultats, distincte de l'espace privé étudiant. | M-F, M-I | Confirmer autorisation institutionnelle et règles applicables avant d'en faire une fonction publique. |

## 5. Hypothèses et points non déterminés à ce stade

Les éléments ci-dessous ne sont pas des décisions métier. Ils devront être renseignés dans la prochaine étape d'identification des acteurs/règles et validés avec l'établissement ou l'encadrant.

1. Dénomination officielle, nombre et hiérarchie des départements/DER, ainsi que périmètre exact du pilote GIT.
2. Sémantique et relations entre formation, filière, diplôme, cycle, niveau, classe, cohorte, groupe, UE, module, matière et cours.
3. Différence entre inscription administrative annuelle, inscription pédagogique et inscription aux évaluations; règles de passage/réinscription.
4. Échelles de notation, coefficients, arrondis, crédits, absences, rattrapages, compensations, capitalisation et règles de jury par formation.
5. Acteurs autorisés à ouvrir, fermer, réouvrir, vérifier, valider, délibérer et publier les notes ou résultats.
6. Délais d'une campagne, fuseau horaire, traitement des brouillons à échéance et modalités d'une réouverture exceptionnelle.
7. Formules, données sources, contrôles et formats des fichiers historiques Excel/Word; stratégie pour données sans matricule ou identifiants contradictoires.
8. Politique de conservation, valeur probante, vérification, correction et sort final des archives et documents; obligations de protection des données applicables.
9. Cycle de vie détaillé des demandes, délais de recours, services assignés et accès aux justificatifs sensibles.
10. Besoins précis des huit départements, y compris les variations de programmes sans modification applicative.
11. Périmètre des inscriptions, paiements, admissions et chatbot du cahier 1.4 par rapport à la présente mission.
12. Objectifs chiffrés de charge, performance, disponibilité, restauration, capacité et contraintes de connectivité.

## 6. Contrôles de cohérence effectués dans cette étape

- Les exigences d'accès sont formulées autour des rôles **et** des périmètres, pas de titres hiérarchiques seuls.
- Le dossier étudiant permanent est distingué des inscriptions et du parcours de formation.
- Les données importées gardent provenance et statut de vérification.
- Les notes soumises, validées, délibérées et publiées ne sont pas confondues; les corrections publiées conservent leurs versions.
- Les réclamations ne modifient pas directement les notes officielles.
- Les collisions d'emploi du temps sont traitées comme contraintes métier, pas seulement comme contrôles d'interface.
- Les documents sont séparés du stockage transactionnel sans perdre leurs métadonnées et leur contrôle d'accès.
- Aucune formule académique, délégation ou règle institutionnelle non fournie n'a été inventée.

**Suite :** faire valider les acteurs, règles et hypothèses avec l'encadreur et les responsables compétents; intégrer les décisions au [rapport de revue](../08-validation/revue-architecturale.md) avant d'utiliser ces propositions pour le développement.
