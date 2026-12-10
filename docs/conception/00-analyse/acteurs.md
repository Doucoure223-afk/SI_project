# Acteurs et responsabilités candidates

Les acteurs ci-dessous sont identifiés par la mission, mais les personnes responsables, délégations, cumuls de fonctions et validations institutionnelles sont **à confirmer**. Les rôles applicatifs sont des ensembles de permissions, pas des classes métier ni des droits automatiques.

| Acteur | Objectifs principaux | Périmètre candidat | Points à valider |
|---|---|---|---|
| Visiteur public | Consulter informations publiques et procédures | Contenu explicitement publié | Existence du portail public et données publiables |
| Candidat | Soumettre une candidature ou consulter son état | Seulement si le périmètre admission est confirmé | Articulation avec eCandidat |
| Étudiant | Consulter son parcours, résultats publiés, horaires; déposer et suivre des demandes | Son propre dossier et ses inscriptions actives/historiques autorisées | Consultation des anciens dossiers et durée de conservation |
| Ancien étudiant | Accéder aux documents conservés et demander des justificatifs | Identité vérifiée; aucune modification des résultats | Procédure de récupération de compte et preuve d'identité |
| Enseignant | Gérer les notes des enseignements attribués, consulter son planning | Affectations pédagogiques et classes autorisées | Qui affecte et qui valide les notes |
| Chef de département | Administrer le périmètre départemental, affectations, campagnes, horaires et rapports | Département assigné et délégation active | Droits exacts de délibération, validation et publication |
| Directeur des études | Coordonner et consulter l'activité académique transversale | Départements et données explicitement autorisés | Pouvoir d'approbation et délégations |
| Direction générale | Consulter indicateurs et dossiers institutionnels autorisés | Permissions explicites, par besoin d'en connaître | Aucune élévation implicite par hiérarchie |
| Secrétariat général / agent habilité | Vérifier les dossiers, traiter les demandes et documents | File de travail et documents affectés | Séparation demandeur, vérificateur, signataire |
| Administrateur fonctionnel | Gérer référentiels, comptes et affectations de rôles | Opérations explicitement habilitées | Séparation de tâches et double approbation |
| Administrateur technique | Exploiter l'infrastructure et diagnostiquer les services | Pas d'accès métier par défaut | Accès d'urgence, masquage et journalisation |
| Jury / membre de délibération | Examiner une session de résultats et enregistrer les décisions autorisées | Session, cohorte et programme délibérés | Composition, quorum, vote, secret et procès-verbal |
| Responsable de données historiques | Préparer, contrôler et valider des imports | Lots de migration délégués | Pouvoir de valider les données académiques importées |
| Prestataire de paiement | Confirmer une transaction si le paiement en ligne est retenu | API de paiement, sans accès aux dossiers académiques | Inclusion du module financier et contrat |
| Fournisseur d'identité / messagerie | Vérifier une identité ou transporter une notification | Données minimales nécessaires | Prestataires autorisés, disponibilité et protection des données |

## Principes de modélisation des acteurs

1. Une personne peut cumuler plusieurs profils; son identité demeure unique.
2. Une attribution de rôle est datée et facultativement restreinte par département/année. La portée pédagogique vient aussi des affectations effectives.
3. Les accès au dossier d'un étudiant sont vérifiés sur le serveur, et non uniquement masqués dans l'interface.
4. Les opérations sensibles (validation, délibération, publication, correction après publication, révocation) doivent distinguer l'initiateur, l'approbateur et le périmètre.
5. Un service externe est un acteur secondaire seulement si son intégration est approuvée.
