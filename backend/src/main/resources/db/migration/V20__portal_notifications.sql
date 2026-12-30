CREATE TABLE IF NOT EXISTS notification_portail (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    utilisateur_id UUID NOT NULL REFERENCES utilisateur(id) ON DELETE CASCADE,
    canal VARCHAR(30) NOT NULL DEFAULT 'PORTAIL',
    titre VARCHAR(200) NOT NULL,
    message TEXT NOT NULL,
    objet_type VARCHAR(80),
    objet_id UUID,
    statut VARCHAR(20) NOT NULL DEFAULT 'NON_LUE',
    date_creation TIMESTAMPTZ NOT NULL DEFAULT now(),
    date_lecture TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_notification_portail_user_date
    ON notification_portail (utilisateur_id, canal, date_creation DESC);
