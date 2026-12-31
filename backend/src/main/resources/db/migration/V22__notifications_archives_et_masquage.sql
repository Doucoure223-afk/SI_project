-- Cycle P001-1 : Archivage durable et masquage personnel des notifications portail
ALTER TABLE notification_portail
  ADD COLUMN IF NOT EXISTS archive_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS masquee_le TIMESTAMPTZ,
  ADD COLUMN IF NOT EXISTS archive_par_id UUID REFERENCES utilisateur(id);

CREATE INDEX IF NOT EXISTS idx_notification_portail_actives
  ON notification_portail (utilisateur_id, date_creation DESC)
  WHERE masquee_le IS NULL AND archive_le IS NULL;

CREATE INDEX IF NOT EXISTS idx_notification_portail_archives
  ON notification_portail (utilisateur_id, date_creation DESC)
  WHERE masquee_le IS NOT NULL OR archive_le IS NOT NULL;
