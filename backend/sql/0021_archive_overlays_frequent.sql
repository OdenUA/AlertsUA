-- 0021: archive_old_threat_overlays() — архивировать то, что уже никогда не
-- будет показано, и вызывать часто (каждые 5 минут, loop `archive-threats`
-- в src/workers/daemon.ts) вместо раза в сутки.
--
-- Применять: psql "$DATABASE_URL" -f 0021_archive_overlays_frequent.sql
--
-- Почему: старая версия (0006) почти ничего не архивировала:
--   * подзапрос NOT EXISTS не связывал air_raid_state_current с регионом угрозы
--     и по сути проверял «есть ли тревога хоть где-то в Украине» — почти всегда да;
--   * `expires_at < NOW()` отбрасывал все строки с expires_at IS NULL.
-- В итоге «активных» оверлеев накопилось ~17 тыс. (из них ~30 моложе часа), и
-- запрос оверлеев для карты каждый раз перебирал их все.
--
-- Критерий согласован с фильтром видимости в map.service.ts / map-bundle.service.ts:
--   * с привязкой к региону (target_uid/origin_uid): видим только пока
--     occurred_at + окно > NOW(), окно не больше 45 минут
--     (THREAT_OVERLAY_MAX_VISIBLE_INTERVAL_SQL);
--   * без привязки: видим пока COALESCE(expires_at, occurred_at + окно) > NOW().
-- Запас в 1 час больше максимального окна, поэтому архивируются только строки,
-- которые уже не могут снова попасть на карту. Если окно в коде станет больше
-- часа — увеличить и интервал здесь.

CREATE OR REPLACE FUNCTION archive_old_threat_overlays()
RETURNS INTEGER AS $$
DECLARE
  archived_count INTEGER;
BEGIN
  UPDATE threat_visual_overlays tvo
  SET status = 'archived',
      updated_at = NOW()
  FROM threat_vectors tv
  WHERE tvo.status = 'active'
    AND tv.vector_id = tvo.vector_id
    AND tv.occurred_at < NOW() - INTERVAL '1 hour'
    AND (
      COALESCE(tv.target_uid, tv.origin_uid) IS NOT NULL
      OR COALESCE(tv.expires_at, tv.occurred_at) < NOW() - INTERVAL '1 hour'
    );

  GET DIAGNOSTICS archived_count = ROW_COUNT;
  RETURN archived_count;
END;
$$ LANGUAGE plpgsql;

COMMENT ON FUNCTION archive_old_threat_overlays() IS
  'Archives active threat overlays that can no longer be shown on the map (occurred over 1 hour ago; unanchored ones also expired over 1 hour ago). Called every 5 minutes by the archive-threats daemon loop. Returns number of archived rows.';
