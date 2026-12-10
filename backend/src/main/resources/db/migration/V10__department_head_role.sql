INSERT INTO role (code, libelle, description)
VALUES ('RESPONSABLE_DEPARTEMENT', 'Chef de département', 'Gestion académique autorisée dans le département nommé')
ON CONFLICT (code) DO NOTHING;
