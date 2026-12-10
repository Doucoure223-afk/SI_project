CREATE TABLE annonce (
  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
  departement_id UUID REFERENCES departement(id),
  titre VARCHAR(180) NOT NULL,
  contenu TEXT NOT NULL,
  statut VARCHAR(20) NOT NULL CHECK (statut IN ('BROUILLON', 'PUBLIEE', 'CLOTUREE')),
  publie_par_id UUID REFERENCES utilisateur(id),
  date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
  date_publication TIMESTAMPTZ,
  date_debut TIMESTAMPTZ NOT NULL DEFAULT now(),
  date_fin TIMESTAMPTZ,
  CHECK (date_fin IS NULL OR date_fin > date_debut),
  CHECK ((statut = 'BROUILLON' AND date_publication IS NULL) OR
         (statut <> 'BROUILLON' AND date_publication IS NOT NULL))
);

ALTER TABLE notification
  ADD COLUMN annonce_id UUID REFERENCES annonce(id);

CREATE UNIQUE INDEX uq_notification_announcement_recipient
  ON notification (annonce_id, destinataire_id)
  WHERE annonce_id IS NOT NULL;

CREATE INDEX idx_annonce_published_scope
  ON annonce (departement_id, date_debut, date_fin)
  WHERE statut = 'PUBLIEE';
CREATE INDEX idx_notification_inbox
  ON notification (destinataire_id, date_creation DESC);
