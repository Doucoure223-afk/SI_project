ALTER TABLE ue_element
  ADD COLUMN coefficient NUMERIC(6,3);

ALTER TABLE ue_element
  ADD CONSTRAINT ck_ue_element_coefficient_positive
  CHECK (coefficient IS NULL OR coefficient > 0);

ALTER TABLE resultat_ec
  ADD COLUMN credits_obtenus NUMERIC(5,2) NOT NULL DEFAULT 0,
  ADD COLUMN deliberation_id UUID REFERENCES deliberation(id);

ALTER TABLE resultat_ue
  ADD COLUMN deliberation_id UUID REFERENCES deliberation(id);

ALTER TABLE resultat_semestre
  ADD COLUMN deliberation_id UUID REFERENCES deliberation(id);

ALTER TABLE deliberation
  ADD COLUMN date_limite_reclamation TIMESTAMPTZ;

CREATE TABLE absence_evaluation (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  inscription_ec_id UUID NOT NULL REFERENCES inscription_ec(id),
  evaluation_id UUID NOT NULL REFERENCES evaluation(id),
  statut VARCHAR(30) NOT NULL CHECK (statut IN ('JUSTIFIEE', 'NON_JUSTIFIEE')),
  motif TEXT NOT NULL,
  enregistre_par_id UUID NOT NULL REFERENCES utilisateur(id),
  date_enregistrement TIMESTAMPTZ NOT NULL DEFAULT now(),
  remplacement_par_id UUID REFERENCES utilisateur(id),
  date_remplacement TIMESTAMPTZ,
  UNIQUE (inscription_ec_id, evaluation_id),
  CHECK (
    (remplacement_par_id IS NULL AND date_remplacement IS NULL)
    OR (remplacement_par_id IS NOT NULL AND date_remplacement IS NOT NULL)
  )
);

CREATE TABLE reclamation_note (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  reference_unique VARCHAR(60) NOT NULL UNIQUE,
  resultat_ec_id UUID NOT NULL REFERENCES resultat_ec(id),
  deliberation_id UUID NOT NULL REFERENCES deliberation(id),
  etudiant_id UUID NOT NULL REFERENCES etudiant(id),
  motif TEXT NOT NULL,
  statut VARCHAR(30) NOT NULL CHECK (statut IN ('SOUMISE', 'ACCEPTEE', 'REJETEE')),
  date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
  decideur_id UUID REFERENCES utilisateur(id),
  date_decision TIMESTAMPTZ,
  commentaire_decision TEXT,
  CHECK (
    (decideur_id IS NULL AND date_decision IS NULL)
    OR (decideur_id IS NOT NULL AND date_decision IS NOT NULL)
  )
);

CREATE TABLE reclamation_piece (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  reclamation_id UUID NOT NULL REFERENCES reclamation_note(id),
  fichier_document_id UUID NOT NULL REFERENCES fichier_document(id),
  date_ajout TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (reclamation_id, fichier_document_id)
);

CREATE INDEX idx_absence_evaluation_course
  ON absence_evaluation (evaluation_id, inscription_ec_id);

CREATE INDEX idx_reclamation_etudiant_date
  ON reclamation_note (etudiant_id, date_creation DESC);

CREATE INDEX idx_reclamation_deliberation_statut
  ON reclamation_note (deliberation_id, statut, date_creation);

CREATE INDEX idx_resultat_ec_deliberation
  ON resultat_ec (deliberation_id, inscription_ec_id);
