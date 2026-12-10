ALTER TABLE utilisateur
  ADD COLUMN etudiant_id UUID UNIQUE REFERENCES etudiant(id);

INSERT INTO role (code, libelle, description)
VALUES ('ETUDIANT', 'Étudiant', 'Accès personnel aux demandes et informations de scolarité')
ON CONFLICT (code) DO NOTHING;

INSERT INTO type_demande (code, libelle, description, delai_cible)
VALUES
  ('ATTESTATION_SCOLARITE', 'Attestation de scolarité', 'Demande de document attestant l’inscription.', 5),
  ('RELEVE_NOTES', 'Relevé de notes', 'Demande de relevé des résultats publiés.', 5),
  ('AUTRE', 'Autre demande', 'Demande adressée au département.', 10)
ON CONFLICT (code) DO NOTHING;
