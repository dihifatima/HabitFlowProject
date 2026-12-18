-- A renommer avec TON prochain numéro de version Flyway (ex. V12__push_status_skipped_by_preference.sql).
-- La colonne push_status est un VARCHAR(32) : la nouvelle valeur SKIPPED_BY_PREFERENCE (21 caractères) rentre.
-- Si une contrainte CHECK avait été générée sur cette colonne, elle refuserait la nouvelle valeur : on la retire.
-- Sans effet si elle n'existe pas.
ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_push_status_check;
