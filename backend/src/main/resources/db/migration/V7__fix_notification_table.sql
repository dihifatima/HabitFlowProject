ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_type_check;
ALTER TABLE notification DROP CONSTRAINT IF EXISTS fk9dtvajp4yqax0tjgvggnpb98o;
ALTER TABLE notification DROP COLUMN IF EXISTS tracked_repo_id;
ALTER TABLE notification DROP COLUMN IF EXISTS commitsha;
ALTER TABLE notification DROP COLUMN IF EXISTS message;
ALTER TABLE notification DROP COLUMN IF EXISTS type;