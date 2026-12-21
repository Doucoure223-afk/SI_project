-- V19 : Catalogue des permissions par rôle (aligné V4.1) et jetons de réinitialisation de mot de passe à usage unique.

CREATE TABLE IF NOT EXISTS permission (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  code VARCHAR(80) NOT NULL UNIQUE,
  libelle VARCHAR(150) NOT NULL,
  categorie VARCHAR(60) NOT NULL DEFAULT 'GENERAL'
);

CREATE TABLE IF NOT EXISTS role_permission (
  role_id UUID NOT NULL REFERENCES role(id) ON DELETE CASCADE,
  permission_id UUID NOT NULL REFERENCES permission(id) ON DELETE CASCADE,
  PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS jeton_reinitialisation_mdp (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
  jeton_hash VARCHAR(64) NOT NULL UNIQUE,
  initie_par_id UUID REFERENCES utilisateur(id),
  date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
  date_expiration TIMESTAMPTZ NOT NULL,
  date_utilisation TIMESTAMPTZ,
  revoque BOOLEAN NOT NULL DEFAULT false,
  canal_notification VARCHAR(40) NOT NULL DEFAULT 'REMISE_LOCALE'
);

CREATE INDEX IF NOT EXISTS idx_jeton_reinit_utilisateur
  ON jeton_reinitialisation_mdp (utilisateur_id, date_expiration DESC);

INSERT INTO permission (code, libelle, categorie) VALUES
  ('IAM_USERS_READ', 'Consulter les comptes utilisateurs et leur détail', 'IAM'),
  ('IAM_USERS_WRITE', 'Créer et modifier les comptes et statuts utilisateurs', 'IAM'),
  ('IAM_ROLES_MANAGE', 'Attribuer ou retirer des rôles et mandats départementaux', 'IAM'),
  ('IAM_PASSWORD_RESET', 'Déclencher une réinitialisation sécurisée de mot de passe', 'IAM'),
  ('IAM_AUDIT_READ', 'Consulter le journal d''audit système', 'AUDIT'),
  ('ADMIN_REFERENTIEL_WRITE', 'Administrer les référentiels techniques et annonces', 'ADMINISTRATION'),
  ('DEPT_PILOTAGE_READ', 'Consulter les effectifs et la progression départementale', 'DEPARTEMENT'),
  ('DEPT_PROGRAMMES_WRITE', 'Gérer les maquettes, affectations et inscriptions du département', 'DEPARTEMENT'),
  ('DEPT_GRADES_VERIFY', 'Vérifier, valider les notes et préparer les délibérations', 'DEPARTEMENT'),
  ('DEPT_RESULTS_PUBLISH', 'Publier officiellement les résultats délibérés du département', 'DEPARTEMENT'),
  ('TEACHER_COURSES_READ', 'Consulter ses enseignements et listes d''inscrits', 'ENSEIGNANT'),
  ('TEACHER_GRADES_SUBMIT', 'Saisir, importer en brouillon et soumettre ses notes', 'ENSEIGNANT'),
  ('STUDENT_SCOLARITE_READ', 'Consulter son dossier, ses inscriptions et résultats publiés', 'ETUDIANT'),
  ('STUDENT_REQUESTS_WRITE', 'Déposer des demandes et réclamations étudiantes', 'ETUDIANT')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permission (role_id, permission_id)
SELECT r.id, p.id
FROM role r
JOIN permission p ON (
  (r.code = 'ADMIN' AND p.code IN (
    'IAM_USERS_READ', 'IAM_USERS_WRITE', 'IAM_ROLES_MANAGE',
    'IAM_PASSWORD_RESET', 'IAM_AUDIT_READ', 'ADMIN_REFERENTIEL_WRITE'
  ))
  OR (r.code = 'RESPONSABLE_DEPARTEMENT' AND p.code IN (
    'DEPT_PILOTAGE_READ', 'DEPT_PROGRAMMES_WRITE', 'DEPT_GRADES_VERIFY', 'DEPT_RESULTS_PUBLISH'
  ))
  OR (r.code = 'ENSEIGNANT' AND p.code IN (
    'TEACHER_COURSES_READ', 'TEACHER_GRADES_SUBMIT'
  ))
  OR (r.code = 'ETUDIANT' AND p.code IN (
    'STUDENT_SCOLARITE_READ', 'STUDENT_REQUESTS_WRITE'
  ))
)
ON CONFLICT DO NOTHING;
