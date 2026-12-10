ALTER TABLE fichier_document
  ADD COLUMN contenu_octets BYTEA;

CREATE INDEX idx_campagne_departement
  ON campagne_saisie ((perimetre_json ->> 'departmentId'));

CREATE INDEX idx_importation_evaluation_campagne
  ON importation (evaluation_id, campagne_id, date_depot DESC);

CREATE INDEX idx_demande_departement_statut
  ON demande_etudiant (departement_id, statut_courant, date_creation DESC);
