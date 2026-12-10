CREATE TABLE revision_note (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  note_id UUID NOT NULL REFERENCES note(id),
  ancienne_valeur NUMERIC(6,2) NOT NULL,
  nouvelle_valeur NUMERIC(6,2) NOT NULL,
  ancien_statut VARCHAR(20) NOT NULL,
  nouveau_statut VARCHAR(20) NOT NULL,
  importation_id UUID NOT NULL REFERENCES importation(id),
  utilisateur_id UUID NOT NULL REFERENCES utilisateur(id),
  date_revision TIMESTAMPTZ NOT NULL DEFAULT now(),
  motif TEXT NOT NULL
);

CREATE INDEX idx_revision_note_note_date
  ON revision_note (note_id, date_revision DESC);
