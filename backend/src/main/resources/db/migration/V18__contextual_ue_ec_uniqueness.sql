-- DB-04 (A3.2 / D1) : Unicité contextualisée par programme pour UE et EC
-- Préserve les codes pédagogiques officiels sans suffixes artificiels.

ALTER TABLE unite_enseignement
  ADD COLUMN IF NOT EXISTS programme_id UUID REFERENCES programme_pedagogique(id);

ALTER TABLE element_constitutif
  ADD COLUMN IF NOT EXISTS programme_id UUID REFERENCES programme_pedagogique(id);

-- Rattachement automatique sûr uniquement lorsqu'une UE ou un EC appartient à un seul programme.
UPDATE unite_enseignement ue
SET programme_id = sub.programme_id
FROM (
  SELECT pu.ue_id, min(pu.programme_id::text)::uuid AS programme_id
  FROM programme_ue pu
  GROUP BY pu.ue_id
  HAVING count(DISTINCT pu.programme_id) = 1
) sub
WHERE ue.id = sub.ue_id
  AND ue.programme_id IS NULL;

UPDATE element_constitutif ec
SET programme_id = sub.programme_id
FROM (
  SELECT uel.ec_id, min(pu.programme_id::text)::uuid AS programme_id
  FROM ue_element uel
  JOIN programme_ue pu ON pu.id = uel.programme_ue_id
  GROUP BY uel.ec_id
  HAVING count(DISTINCT pu.programme_id) = 1
) sub
WHERE ec.id = sub.ec_id
  AND ec.programme_id IS NULL;

ALTER TABLE unite_enseignement
  DROP CONSTRAINT IF EXISTS unite_enseignement_code_ue_key;

ALTER TABLE element_constitutif
  DROP CONSTRAINT IF EXISTS element_constitutif_code_ec_key;

CREATE UNIQUE INDEX IF NOT EXISTS uq_unite_enseignement_programme_code
  ON unite_enseignement (programme_id, code_ue)
  WHERE programme_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_unite_enseignement_global_code
  ON unite_enseignement (code_ue)
  WHERE programme_id IS NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_element_constitutif_programme_code
  ON element_constitutif (programme_id, code_ec)
  WHERE programme_id IS NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_element_constitutif_global_code
  ON element_constitutif (code_ec)
  WHERE programme_id IS NULL;
