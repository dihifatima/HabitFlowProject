-- Enrichissement de la table notification pour l'US 6.2
ALTER TABLE notification
    ADD COLUMN IF NOT EXISTS title VARCHAR(120),
    ADD COLUMN IF NOT EXISTS body VARCHAR(500),
    ADD COLUMN IF NOT EXISTS reminder_id UUID,
    ADD COLUMN IF NOT EXISTS habit_id UUID,
    ADD COLUMN IF NOT EXISTS push_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN IF NOT EXISTS push_error VARCHAR(500),
    ADD COLUMN IF NOT EXISTS sent_at TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_notification_client_read_created
    ON notification (client_id, read, created_at DESC);

-- Ajout de updated_at sur la table existante de NotificationPushToken
-- (Utilise "NotificationPushToken" entre guillemets si la table respecte la casse exacte,
-- ou notification_push_token si SpringPhysicalNamingStrategy l'a passée en snake_case)
ALTER TABLE notification_push_token
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP,
    ALTER COLUMN expo_push_token TYPE VARCHAR(512);
