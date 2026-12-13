-- Forward-only correction of the institutional name inserted by V3__demo_data.sql.
UPDATE etablissement
SET nom = 'École Nationale d''Ingénieurs Abderhamane Baba Touré'
WHERE (id = '00000000-0000-0000-0000-000000000001' OR code = 'ENI-ABT')
  AND nom <> 'École Nationale d''Ingénieurs Abderhamane Baba Touré';
