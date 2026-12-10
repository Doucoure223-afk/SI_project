CREATE TABLE correction_reclamation_note (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  reclamation_id UUID NOT NULL UNIQUE REFERENCES reclamation_note(id),
  note_id UUID NOT NULL REFERENCES note(id),
  evaluation_id UUID NOT NULL REFERENCES evaluation(id),
  ancienne_valeur NUMERIC(6,2) NOT NULL,
  nouvelle_valeur NUMERIC(6,2) NOT NULL,
  ancienne_mcc NUMERIC(6,2) NOT NULL,
  nouvelle_mcc NUMERIC(6,2) NOT NULL,
  ancienne_nef NUMERIC(6,2) NOT NULL,
  nouvelle_nef NUMERIC(6,2) NOT NULL,
  ancienne_moyenne NUMERIC(6,2) NOT NULL,
  nouvelle_moyenne NUMERIC(6,2) NOT NULL,
  ancienne_version VARCHAR(20),
  nouvelle_version VARCHAR(20) NOT NULL,
  corrige_par_id UUID NOT NULL REFERENCES utilisateur(id),
  date_correction TIMESTAMPTZ NOT NULL DEFAULT now(),
  motif TEXT NOT NULL,
  CHECK (ancienne_valeur <> nouvelle_valeur)
);

CREATE TABLE calendrier_rattrapage (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  departement_id UUID NOT NULL REFERENCES departement(id),
  annee_id UUID NOT NULL REFERENCES annee_academique(id),
  date_session TIMESTAMPTZ NOT NULL,
  defini_par_id UUID NOT NULL REFERENCES utilisateur(id),
  date_definition TIMESTAMPTZ NOT NULL DEFAULT now(),
  UNIQUE (departement_id, annee_id)
);

CREATE INDEX idx_calendrier_rattrapage_year
  ON calendrier_rattrapage (annee_id, departement_id);
