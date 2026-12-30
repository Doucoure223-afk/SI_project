-- Lot 1 : Archivage logique traçable pour désencombrer les listes actives sans perte d'historique
ALTER TABLE annonce
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

ALTER TABLE autorisation_correction_enseignant
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

ALTER TABLE campagne_saisie
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

ALTER TABLE importation
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

ALTER TABLE demande_etudiant
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

CREATE INDEX IF NOT EXISTS idx_annonce_archive_le ON annonce (archive_le) WHERE archive_le IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_autorisation_corr_archive_le ON autorisation_correction_enseignant (archive_le) WHERE archive_le IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_campagne_saisie_archive_le ON campagne_saisie (archive_le) WHERE archive_le IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_importation_archive_le ON importation (archive_le) WHERE archive_le IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_demande_etudiant_archive_le ON demande_etudiant (archive_le) WHERE archive_le IS NOT NULL;
