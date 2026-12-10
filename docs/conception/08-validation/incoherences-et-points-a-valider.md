# Incohérences, limites et points à valider

## 1. Incohérences repérées et décisions de modélisation

| Sujet | Risque | Traitement dans la proposition | Validation encore requise |
|---|---|---|---|
| Huit départements cibles vs premier pilote GIT | Modèle mono-département ou séparation de données inadéquate | Département est un référentiel commun; chaque affectation et autorisation est contextualisée | Confirmer noms, structure et périmètre GIT réel |
| Personne, compte et profil métier confondus | Multiplication des dossiers et comptes sans lien | Entités distinctes; une personne peut porter plusieurs profils fonctionnels | Confirmer comptes partagés, profils externes et règles d'identité |
| Inscription annuelle confondue avec classe annuelle | Perte de l'historique lors d'un changement de classe | `AcademicEnrollment` est permanent par année; `ClassPlacement` et `GroupPlacement` historisent les changements | Confirmer comment l'établissement gère transferts/réorientations |
| Programme versionné vs année/semestre réel | Une modification future altère un ancien calcul | `ProgramVersion` et `ProgramPeriod` sont séparés de `AcademicYear` et `AcademicPeriod` | Confirmer période de validité et règles de transition |
| Notes, validation, délibération, publication confondues | Résultats accessibles prématurément ou modifiés sans preuve | Révisions de notes, décision de jury, résultat versionné et publication séparés | Confirmer les acteurs et la procédure de validation |
| Réclamation assimilée à la correction de note | Un étudiant pourrait écrire dans la note officielle | Réclamation distincte, liée à la version contestée; correction par nouveau workflow | Délais, service compétent et voie de recours |
| Données importées réputées officielles | Faux relevés ou données non fiables | Chaque révision historique garde provenance et état de vérification | Critères et autorité de certification historique |
| Classe, salle et enseignant en conflit d'horaire | Double réservation en concurrence | Vérification métier + contrôle transactionnel; intervalle semi-ouvert | Conception physique PostgreSQL et tests de concurrence |
| Fichier confondu avec donnée transactionnelle | Fuite, suppression d'archive ou DB lourde | Fichiers protégés hors base; métadonnées/empreinte/autorisation dans base | Service de stockage, chiffrement, antivirus et rétention |
| Rôle hiérarchique interprété comme privilège total | Accès transversal non justifié | Permissions explicites, périmètres et moindre privilège | Matrice de délégation signée par établissement |
| « Réponse » de demande confondue avec événement de statut | L'échange demandeur/service n'est pas modélisé | `RequestMessage` séparé de `RequestEvent` dans le MLD et les classes | Règles de visibilité, archivage et pièces de réponse |
| Affectation administrative enseignant confondue avec charge d'un cours | Impossible de représenter les affectations multi-département | `TeacherDepartmentAssignment` séparée de `TeachingAssignment` | Terminologie et dossiers RH réels |
| Disponibilité enseignant absente du simple emploi du temps | Le planning pourrait ignorer les indisponibilités déclarées | `TeacherAvailability` distincte des séances planifiées | Récurrences, priorité, saisie et exceptions |
| Demandes du cahier 1.4 non détaillées par le brief actuel | Ajouter silencieusement des modules hors priorité | `ENI-CDC-*` isolées en éléments à arbitrer | Admission/eCandidat, paiement, chatbot et résultats publics |

## 2. Arbitrages de règles métier avant développement

1. **Cycle académique :** dénominations et relations exactes de formations, diplômes, niveaux, classes, cohortes, groupes, UEs, modules et matières.
2. **Inscription :** critères d'admission, réinscription, pièces, paiement éventuel, statut de l'ancien étudiant, transferts et double cursus.
3. **Notation :** échelle, poids, arrondis, absences, dispense, rattrapage, compensation, capitalisation, validations et crédits.
4. **Campagnes :** fuseau officiel, délai, fermeture automatique, réouverture, double approbation et traitement des brouillons.
5. **Notes :** qui affecte, saisit, vérifie, valide et publie; corrections après publication; séparation de fonctions.
6. **Jury :** composition, quorum, décision, procès-verbal, participation, vote et approbation.
7. **Demandes :** statuts effectivement utilisés, transitions, responsabilité service/agent, SLA, complément et annulation.
8. **Documents :** signataire, numérotation, modèle, signature, révocation, code de vérification, anciens documents et conservation.
9. **Imports :** fichiers anonymisés représentatifs, mappings, qualité des identifiants, conflit de doublon et validation.
10. **Protection :** base légale, accès, droits des personnes, durées de conservation, archivage, anonymisation et notification d'incident.
11. **Exploitation :** hébergeur, résidence, charge, disponibilité, RPO/RTO, restauration, surveillance et continuité.
12. **Périmètre optionnel :** admission, paiement distant, chatbot, vérification publique de diplômes et publication publique.

## 3. Limites de cette livraison

- Les diagrammes sont des sources Mermaid/PlantUML; aucune image rendue n'est incluse. Leur rendu doit être vérifié dans l'environnement de revue choisi.
- Le MCD est complet au niveau des entités et associations principales, mais n'encode pas chaque invariant de gestion ni toute cardinalité conditionnelle dans le dessin; les notes et le schéma relationnel les précisent.
- Le modèle du paiement, des admissions en ligne, du chatbot, des alertes de présence et d'autres domaines RH/finances non spécifiés n'est pas développé.
- L'import de fichiers Word est conditionné à des modèles structurés; la reconnaissance libre/non structurée n'est pas promise.
- La conformité légale, la politique officielle de conservation et la procédure de signature doivent être examinées par l'établissement.
- Les hypothèses techniques de haute disponibilité et de choix d'hébergement ne sont pas figées.

## 4. Critères d'acceptation d'une prochaine revue

- Approbation du vocabulaire organisationnel et pédagogique.
- Validation par le Directeur des études et services compétents du workflow notes/jury/publication.
- Validation des responsabilités et permissions par des responsables des départements pilotes.
- Relecture du MCD/MLD par encadreur ou DBA; concordance des cardinalités et contraintes temporelles.
- Revue de sécurité sur menaces, séparation de tâches, journaux, documents et récupération de compte.
- Approbation des arbitrages du cahier des charges antérieur; mise à jour des exigences et diagrammes concernés.
- Définition de données de test synthétiques et de critères de recette avant démarrage du développement métier.
