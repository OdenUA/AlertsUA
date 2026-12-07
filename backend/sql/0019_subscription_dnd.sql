-- «Не турбувати» (do-not-disturb) per subscription.
-- Push worker skips dispatches (status 'skipped', provider_error_code 'DND_ACTIVE')
-- while the local time in dnd_timezone is inside [dnd_start_minute, dnd_end_minute).
-- The window may wrap past midnight (23:00–07:00); start = end means an empty window.
-- Defaults keep current behaviour (dnd off). Apply BEFORE deploying the backend
-- that selects these columns.

ALTER TABLE subscriptions
  ADD COLUMN IF NOT EXISTS dnd_enabled BOOLEAN NOT NULL DEFAULT FALSE,
  ADD COLUMN IF NOT EXISTS dnd_start_minute SMALLINT NOT NULL DEFAULT 1380,
  ADD COLUMN IF NOT EXISTS dnd_end_minute SMALLINT NOT NULL DEFAULT 420,
  ADD COLUMN IF NOT EXISTS dnd_timezone TEXT NOT NULL DEFAULT 'Europe/Kyiv';

ALTER TABLE subscriptions
  DROP CONSTRAINT IF EXISTS subscriptions_dnd_start_minute_check;
ALTER TABLE subscriptions
  ADD CONSTRAINT subscriptions_dnd_start_minute_check
  CHECK (dnd_start_minute BETWEEN 0 AND 1439);

ALTER TABLE subscriptions
  DROP CONSTRAINT IF EXISTS subscriptions_dnd_end_minute_check;
ALTER TABLE subscriptions
  ADD CONSTRAINT subscriptions_dnd_end_minute_check
  CHECK (dnd_end_minute BETWEEN 0 AND 1439);
