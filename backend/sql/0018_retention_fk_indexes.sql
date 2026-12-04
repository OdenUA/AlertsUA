-- 0018: индексы под внешние ключи subscription_runtime_state → air_raid_events
--
-- ВАЖНО: CREATE INDEX CONCURRENTLY нельзя выполнять внутри транзакции —
-- применять через psql БЕЗ ключа -1:
--   psql "$DATABASE_URL" -f 0018_retention_fk_indexes.sql
--
-- Без них каждый DELETE из air_raid_events (retention-воркер) дважды
-- сканирует subscription_runtime_state целиком при проверке внешних ключей.

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_subscription_runtime_last_start_event
  ON subscription_runtime_state(last_start_event_id);

CREATE INDEX CONCURRENTLY IF NOT EXISTS idx_subscription_runtime_last_end_event
  ON subscription_runtime_state(last_end_event_id);
