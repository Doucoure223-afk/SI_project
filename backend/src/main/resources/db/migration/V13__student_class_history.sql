CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE groupe_pedagogique (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  classe_id UUID NOT NULL REFERENCES classe(id),
  code VARCHAR(40) NOT NULL,
  libelle VARCHAR(120) NOT NULL,
  statut VARCHAR(20) NOT NULL DEFAULT 'ACTIF',
  UNIQUE (classe_id, code)
);

CREATE TABLE affectation_classe (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  inscription_id UUID NOT NULL REFERENCES inscription_pedagogique(id),
  promotion_id UUID NOT NULL REFERENCES promotion(id),
  programme_id UUID NOT NULL REFERENCES programme_pedagogique(id),
  date_debut DATE NOT NULL,
  date_fin DATE,
  motif TEXT,
  auteur_id UUID REFERENCES utilisateur(id),
  date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
  CHECK (date_fin IS NULL OR date_fin >= date_debut),
  EXCLUDE USING gist (
    inscription_id WITH =,
    daterange(date_debut, date_fin, '[]') WITH &&
  )
);

CREATE UNIQUE INDEX ux_affectation_classe_courante
  ON affectation_classe (inscription_id)
  WHERE date_fin IS NULL;

CREATE TABLE affectation_groupe (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  affectation_classe_id UUID NOT NULL REFERENCES affectation_classe(id),
  groupe_id UUID NOT NULL REFERENCES groupe_pedagogique(id),
  date_debut DATE NOT NULL,
  date_fin DATE,
  motif TEXT,
  CHECK (date_fin IS NULL OR date_fin >= date_debut),
  EXCLUDE USING gist (
    affectation_classe_id WITH =,
    daterange(date_debut, date_fin, '[]') WITH &&
  )
);

INSERT INTO affectation_classe
  (inscription_id, promotion_id, programme_id, date_debut, motif)
SELECT id, promotion_id, programme_id, date_inscription,
       'Affectation initiale issue des inscriptions existantes'
FROM inscription_pedagogique;
