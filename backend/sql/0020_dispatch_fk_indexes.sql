-- 0020: индексы под внешние ключи notification_dispatches → subscriptions /
-- device_installations / device_push_tokens (все ON DELETE CASCADE).
--
-- ВАЖНО: CREATE INDEX CONCURRENTLY нельзя выполнять внутри транзакции —
-- применять через psql БЕЗ ключа -1:
--   psql "$DATABASE_URL" -f 0020_dispatch_fk_indexes.sql
--
-- Существующие индексы, начинающиеся с subscription_id, частичные
-- (status = 'queued' / event_id IS NOT NULL), а по installation_id и token_id
-- индексов не было вовсе. Поэтому каждый DELETE из subscriptions,
-- device_installations или device_push_tokens при каскаде делал parallel
-- seq scan всей notification_dispatches (~1.8 ГБ): DELETE FROM subscriptions
-- в среднем занимал ~1 с и давал ~97% чтений с диска базы alerts_ua.

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_notification_dispatches_subscription_id
  ON notification_dispatches(subscription_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_notification_dispatches_installation_id
  ON notification_dispatches(installation_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_notification_dispatches_token_id
  ON notification_dispatches(token_id);
