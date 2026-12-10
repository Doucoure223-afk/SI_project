INSERT INTO type_evaluation (id, code, libelle, categorie, actif)
VALUES
  (gen_random_uuid(), 'CONTROLE_CONTINU', 'Contrôle continu', 'CONTROLE_CONTINU', true),
  (gen_random_uuid(), 'EXAMEN', 'Examen', 'EXAMEN', true),
  (gen_random_uuid(), 'TRAVAUX_PRATIQUES', 'Travaux pratiques', 'TRAVAUX_PRATIQUES', true)
ON CONFLICT (code) DO NOTHING;
