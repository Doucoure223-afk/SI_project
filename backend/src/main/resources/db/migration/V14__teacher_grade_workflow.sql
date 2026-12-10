INSERT INTO role (code, libelle, description)
VALUES ('ENSEIGNANT', 'Enseignant', 'Accès personnel aux cours, emplois du temps et notes affectés')
ON CONFLICT (code) DO NOTHING;

INSERT INTO utilisateur_role (utilisateur_id, role_id, date_debut)
SELECT u.id, r.id, current_date
FROM utilisateur u
JOIN role r ON r.code = 'ENSEIGNANT'
WHERE u.enseignant_id IS NOT NULL
  AND NOT EXISTS (
    SELECT 1 FROM utilisateur_role ur
    WHERE ur.utilisateur_id = u.id AND ur.role_id = r.id
  );

INSERT INTO type_evaluation (code, libelle, categorie, actif)
VALUES ('DEVOIR', 'Devoir', 'DEVOIR', true)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE soumission_note (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  evaluation_id UUID NOT NULL REFERENCES evaluation(id),
  enseignant_id UUID NOT NULL REFERENCES enseignant(id),
  campagne_id UUID REFERENCES campagne_saisie(id),
  statut VARCHAR(20) NOT NULL CHECK (statut IN ('SOUMISE', 'VALIDEE', 'RETOURNEE', 'SUPERSEDEE')),
  date_soumission TIMESTAMPTZ NOT NULL DEFAULT now(),
  decideur_id UUID REFERENCES utilisateur(id),
  date_decision TIMESTAMPTZ,
  commentaire_decision TEXT,
  CHECK ((decideur_id IS NULL AND date_decision IS NULL) OR
         (decideur_id IS NOT NULL AND date_decision IS NOT NULL))
);

CREATE TABLE soumission_note_ligne (
  soumission_id UUID NOT NULL REFERENCES soumission_note(id),
  note_id UUID NOT NULL REFERENCES note(id),
  valeur_soumise NUMERIC(6,2) NOT NULL,
  PRIMARY KEY (soumission_id, note_id)
);

CREATE TABLE autorisation_correction_enseignant (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  evaluation_id UUID NOT NULL REFERENCES evaluation(id),
  enseignant_id UUID NOT NULL REFERENCES enseignant(id),
  autorisateur_id UUID NOT NULL REFERENCES utilisateur(id),
  motif TEXT NOT NULL,
  date_debut TIMESTAMPTZ NOT NULL,
  date_expiration TIMESTAMPTZ NOT NULL,
  date_fermeture TIMESTAMPTZ,
  CHECK (date_expiration > date_debut),
  CHECK (date_fermeture IS NULL OR date_fermeture >= date_debut)
);

CREATE TABLE revision_note_enseignant (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  note_id UUID NOT NULL REFERENCES note(id),
  ancienne_valeur NUMERIC(6,2),
  nouvelle_valeur NUMERIC(6,2),
  ancien_statut VARCHAR(20),
  nouveau_statut VARCHAR(20) NOT NULL,
  enseignant_id UUID NOT NULL REFERENCES enseignant(id),
  date_revision TIMESTAMPTZ NOT NULL DEFAULT now(),
  motif TEXT
);

CREATE INDEX idx_soumission_note_evaluation_date
  ON soumission_note (evaluation_id, date_soumission DESC);
CREATE INDEX idx_autorisation_correction_enseignant_active
  ON autorisation_correction_enseignant (enseignant_id, evaluation_id, date_expiration)
  WHERE date_fermeture IS NULL;
CREATE INDEX idx_revision_note_enseignant_note_date
  ON revision_note_enseignant (note_id, date_revision DESC);
