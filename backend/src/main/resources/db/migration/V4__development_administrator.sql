-- Compte uniquement destiné à l'environnement local de démonstration.
INSERT INTO role (id, code, libelle, description) VALUES ('00000000-0000-0000-0000-000000000081', 'ADMIN', 'Administrateur', 'Accès à la gestion des données');
INSERT INTO utilisateur (id, login, email, mot_de_passe_hash, statut) VALUES ('00000000-0000-0000-0000-000000000082', 'admin', 'admin@eniabt.local', '{noop}change-me', 'ACTIF');
INSERT INTO utilisateur_role (utilisateur_id, role_id, date_debut) VALUES ('00000000-0000-0000-0000-000000000082', '00000000-0000-0000-0000-000000000081', '2026-10-01');
