ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_type_check;
ALTER TABLE notification DROP CONSTRAINT IF EXISTS fk9dtvajp4yqax0tjgvggnpb98o;
UPDATE notification SET body = message WHERE body IS NULL AND message IS NOT NULL;
ALTER TABLE notification DROP COLUMN IF EXISTS tracked_repo_id;
ALTER TABLE notification DROP COLUMN IF EXISTS commitsha;
ALTER TABLE notification DROP COLUMN IF EXISTS message;
ALTER TABLE notification DROP COLUMN IF EXISTS type;
