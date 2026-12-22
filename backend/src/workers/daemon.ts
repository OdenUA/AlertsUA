/**
 * Long-running worker daemon: one NestJS context, periodic loops inside.
 *
 * Replaces the systemd timer + oneshot pattern for poll / telegram-ingest /
 * telegram-parse. A oneshot run cost ~1.3 s of CPU, almost all of it Node
 * startup and the AppModule bootstrap (the actual work of an idle parse run
 * is ~60 ms), three times every 15 s — about a quarter of a CPU core.
 *
 *   node dist/workers/daemon.js poll
 *   node dist/workers/daemon.js telegram-ingest telegram-parse
 *
 * Each loop runs its iterations sequentially (no overlap), start-to-start every
 * `intervalMs`. Hang protection keeps the oneshot semantics: if an iteration
 * exceeds `timeoutMs`, the process exits with code 1 and systemd
 * (Restart=always) starts a fresh one. A failed iteration is logged and the
 * loop carries on, as a failed oneshot used to be retried by its timer.
 *
 * The oneshot entrypoints (poll.ts, telegram-ingest.ts, telegram-parse.ts)
 * stay available for manual runs.
 */
import { INestApplicationContext, Logger } from '@nestjs/common';
import { NestFactory } from '@nestjs/core';
import { AppModule } from '../app.module';
import { AlertsService } from '../modules/alerts/alerts.service';
import { MapService } from '../modules/map/map.service';
import { GeminiThreatParserService } from '../modules/telegram/gemini-threat-parser.service';
import { TelegramIngestService } from '../modules/telegram/telegram-ingest.service';

type LoopDefinition = {
  intervalEnv: string;
  defaultIntervalMs: number;
  timeoutEnv: string;
  defaultTimeoutMs: number;
  run: (app: INestApplicationContext) => Promise<unknown>;
  /** Idle iterations are only counted, not logged, to keep the journal quiet. */
  isIdle: (result: any) => boolean;
};

const LOOPS: Record<string, LoopDefinition> = {
  poll: {
    intervalEnv: 'WORKER_POLL_INTERVAL_MS',
    defaultIntervalMs: 15_000,
    timeoutEnv: 'WORKER_POLL_TIMEOUT_MS',
    defaultTimeoutMs: 120_000,
    run: (app) => app.get(AlertsService).runPollCycle(),
    isIdle: (result) => result?.changed === false && !result?.error_code,
  },
  'telegram-ingest': {
    intervalEnv: 'WORKER_TELEGRAM_INGEST_INTERVAL_MS',
    defaultIntervalMs: 15_000,
    timeoutEnv: 'WORKER_TELEGRAM_INGEST_TIMEOUT_MS',
    defaultTimeoutMs: 120_000,
    run: (app) => app.get(TelegramIngestService).pollChannels(),
    isIdle: (result) => !result?.inserted_messages && !result?.queued_jobs,
  },
  'telegram-parse': {
    intervalEnv: 'WORKER_TELEGRAM_PARSE_INTERVAL_MS',
    defaultIntervalMs: 15_000,
    timeoutEnv: 'WORKER_TELEGRAM_PARSE_TIMEOUT_MS',
    defaultTimeoutMs: 5 * 60_000,
    run: (app) => app.get(GeminiThreatParserService).processPendingJobs(),
    isIdle: (result) => !result?.picked_jobs,
  },
  // Keeps threat_visual_overlays.status = 'active' down to what the map can
  // still show (sql/0021), so the map overlay query does not scan thousands of
  // stale rows. MapService already logs non-zero archive counts.
  'archive-threats': {
    intervalEnv: 'WORKER_ARCHIVE_THREATS_INTERVAL_MS',
    defaultIntervalMs: 5 * 60_000,
    timeoutEnv: 'WORKER_ARCHIVE_THREATS_TIMEOUT_MS',
    defaultTimeoutMs: 2 * 60_000,
    run: (app) => app.get(MapService).archiveOldThreats(),
    isIdle: () => true,
  },
};

const MIN_DELAY_MS = 1_000;
const HEARTBEAT_MS = 10 * 60_000;
const APP_CLOSE_GRACE_MS = 5_000;

const logger = new Logger('WorkerDaemon');

function readMs(envName: string, fallback: number, min: number) {
  const value = Number(process.env[envName]);
  return Number.isFinite(value) && value >= min ? value : fallback;
}

class Stopper {
  stopping = false;
  private wakers = new Set<() => void>();

  stop() {
    this.stopping = true;
    for (const wake of this.wakers) {
      wake();
    }
    this.wakers.clear();
  }

  /** Sleeps for `ms`, returning early when stop() is called. */
  sleep(ms: number) {
    if (this.stopping) {
      return Promise.resolve();
    }
    return new Promise<void>((resolve) => {
      const done = () => {
        clearTimeout(timer);
        this.wakers.delete(done);
        resolve();
      };
      const timer = setTimeout(done, ms);
      this.wakers.add(done);
    });
  }
}

function withWatchdog<T>(name: string, promise: Promise<T>, timeoutMs: number): Promise<T> {
  let timer: NodeJS.Timeout | undefined;
  const watchdog = new Promise<never>(() => {
    timer = setTimeout(() => {
      // The hung promise cannot be cancelled (e.g. a stuck MTProto RPC), so the
      // only safe recovery is a fresh process: systemd restarts the unit.
      logger.error(`${name}: iteration exceeded ${timeoutMs}ms, exiting for a clean restart`);
      process.exit(1);
    }, timeoutMs);
  });
  return Promise.race([promise, watchdog]).finally(() => clearTimeout(timer));
}

async function runLoop(
  name: string,
  loop: LoopDefinition,
  app: INestApplicationContext,
  stopper: Stopper,
) {
  const intervalMs = readMs(loop.intervalEnv, loop.defaultIntervalMs, MIN_DELAY_MS);
  const timeoutMs = readMs(loop.timeoutEnv, loop.defaultTimeoutMs, 10_000);
  logger.log(`${name}: started (interval ${intervalMs}ms, timeout ${timeoutMs}ms)`);

  const stats = { iterations: 0, idle: 0, errors: 0, totalMs: 0, maxMs: 0 };
  let lastHeartbeat = Date.now();

  while (!stopper.stopping) {
    const startedAt = Date.now();
    try {
      const result = await withWatchdog(name, loop.run(app), timeoutMs);
      if (loop.isIdle(result)) {
        stats.idle += 1;
      } else {
        logger.log(`${name}: ${JSON.stringify(result)}`);
      }
    } catch (error) {
      stats.errors += 1;
      logger.error(
        `${name}: iteration failed: ${error instanceof Error ? error.message : String(error)}`,
        error instanceof Error ? error.stack : undefined,
      );
    }

    const elapsed = Date.now() - startedAt;
    stats.iterations += 1;
    stats.totalMs += elapsed;
    stats.maxMs = Math.max(stats.maxMs, elapsed);

    if (Date.now() - lastHeartbeat >= HEARTBEAT_MS) {
      logger.log(
        `${name}: heartbeat iterations=${stats.iterations} idle=${stats.idle} errors=${stats.errors} ` +
          `avg_ms=${Math.round(stats.totalMs / stats.iterations)} max_ms=${stats.maxMs}`,
      );
      Object.assign(stats, { iterations: 0, idle: 0, errors: 0, totalMs: 0, maxMs: 0 });
      lastHeartbeat = Date.now();
    }

    await stopper.sleep(Math.max(MIN_DELAY_MS, intervalMs - elapsed));
  }

  logger.log(`${name}: stopped`);
}

async function main() {
  const names = process.argv.slice(2);
  const unknown = names.filter((name) => !LOOPS[name]);
  if (names.length === 0 || unknown.length > 0) {
    console.error(
      `Usage: node dist/workers/daemon.js <${Object.keys(LOOPS).join('|')}>...` +
        (unknown.length > 0 ? `\nUnknown loop(s): ${unknown.join(', ')}` : ''),
    );
    process.exit(2);
  }

  const app = await NestFactory.createApplicationContext(AppModule, {
    logger: ['error', 'warn', 'log'],
  });

  const stopper = new Stopper();
  const onSignal = (signal: NodeJS.Signals) => {
    logger.log(`${signal} received, finishing current iterations`);
    stopper.stop();
  };
  process.once('SIGTERM', onSignal);
  process.once('SIGINT', onSignal);

  try {
    await Promise.all(names.map((name) => runLoop(name, LOOPS[name], app, stopper)));
  } finally {
    // Global fetch keep-alive sockets can keep Node alive after close(), so the
    // grace period is bounded and the process exits explicitly.
    await Promise.race([
      app.close().catch((error) => logger.error(`app.close() failed: ${String(error)}`)),
      new Promise((resolve) => setTimeout(resolve, APP_CLOSE_GRACE_MS)),
    ]);
  }
  process.exit(0);
}

void main().catch((error) => {
  console.error(error);
  process.exit(1);
});
