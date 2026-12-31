-- Cycle P001-2 : Archivage instantané et consultation historique des rapports départementaux
CREATE TABLE IF NOT EXISTS rapport_departement (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  departement_id UUID NOT NULL REFERENCES departement(id),
  titre VARCHAR(200) NOT NULL,
  annee_id UUID REFERENCES annee_academique(id),
  semestre_id UUID REFERENCES semestre(id),
  filiere_id UUID REFERENCES filiere(id),
  periode_libelle VARCHAR(140),
  version_num INTEGER NOT NULL DEFAULT 1,
  genere_par_id UUID NOT NULL REFERENCES utilisateur(id),
  date_generation TIMESTAMPTZ NOT NULL DEFAULT now(),
  donnees_json JSONB NOT NULL,
  archive_le TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_rapport_departement_scope_date
  ON rapport_departement (departement_id, date_generation DESC);
