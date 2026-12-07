/**
 * «Не турбувати» (do-not-disturb) window of a subscription.
 * Minutes are minutes-of-day (0..1439) in the subscriber's IANA time zone.
 */
export type DndSettings = {
  dnd_enabled: boolean;
  dnd_start_minute: number;
  dnd_end_minute: number;
  dnd_timezone: string;
};

export const DND_DEFAULTS: DndSettings = {
  dnd_enabled: false,
  dnd_start_minute: 23 * 60,
  dnd_end_minute: 7 * 60,
  dnd_timezone: 'Europe/Kyiv',
};

const formatterCache = new Map<string, Intl.DateTimeFormat | null>();

function formatterFor(timeZone: string): Intl.DateTimeFormat | null {
  if (formatterCache.has(timeZone)) return formatterCache.get(timeZone) ?? null;
  let formatter: Intl.DateTimeFormat | null;
  try {
    formatter = new Intl.DateTimeFormat('en-GB', {
      timeZone,
      hour: '2-digit',
      minute: '2-digit',
      hourCycle: 'h23',
    });
  } catch {
    formatter = null;
  }
  formatterCache.set(timeZone, formatter);
  return formatter;
}

export function isValidTimeZone(timeZone: string): boolean {
  return formatterFor(timeZone) !== null;
}

/** Minutes-of-day of [now] in [timeZone]; null for an unknown zone. */
export function localMinutesOfDay(now: Date, timeZone: string): number | null {
  const formatter = formatterFor(timeZone);
  if (!formatter) return null;
  let hour = 0;
  let minute = 0;
  for (const part of formatter.formatToParts(now)) {
    if (part.type === 'hour') hour = Number(part.value);
    if (part.type === 'minute') minute = Number(part.value);
  }
  return (hour % 24) * 60 + minute;
}

/** [start, end) with wrap past midnight; start === end is an empty window. */
export function isInDndWindow(nowMinute: number, start: number, end: number): boolean {
  if (start === end) return false;
  if (start < end) return nowMinute >= start && nowMinute < end;
  return nowMinute >= start || nowMinute < end;
}

/**
 * True when the push must NOT be sent right now. Fails open: an unknown
 * time zone or malformed minutes never suppress an alert.
 */
export function isDndActive(settings: DndSettings, now: Date = new Date()): boolean {
  if (!settings.dnd_enabled) return false;
  const start = Number(settings.dnd_start_minute);
  const end = Number(settings.dnd_end_minute);
  if (!Number.isInteger(start) || !Number.isInteger(end)) return false;
  const nowMinute = localMinutesOfDay(now, settings.dnd_timezone || DND_DEFAULTS.dnd_timezone);
  if (nowMinute === null) return false;
  return isInDndWindow(nowMinute, start, end);
}
