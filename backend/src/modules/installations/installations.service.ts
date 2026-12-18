import { BadRequestException, Injectable, UnauthorizedException } from '@nestjs/common';
import { createHash, randomUUID } from 'crypto';
import type { PoolClient } from 'pg';
import { DatabaseService } from '../../common/database/database.service';
import { TimeUtil } from '../../common/utils/time.util';
import { RegisterInstallationDto } from './dto/register-installation.dto';
import { UpdateInstallationDto } from './dto/update-installation.dto';

type InstallationIdentity = {
  installation_id: string;
  platform: string;
  locale: string;
  app_version: string;
  app_build: string | null;
  device_model: string | null;
  notifications_enabled: boolean;
  status: string;
  android_id: string | null;
  last_seen_at: string;
};

@Injectable()
export class InstallationsService {
  constructor(
    private readonly databaseService: DatabaseService,
  ) {}

  async register(dto: RegisterInstallationDto) {
    this.ensureDatabaseConfigured();

    const installationId = randomUUID();
    const installationToken = randomUUID();
    const now = TimeUtil.getNowInKyiv();

    await this.databaseService.withTransaction(async (client) => {
      // Lock before any row locks so concurrent registrations with the same token
      // queue up here instead of deadlocking on rows they lock in different order.
      await this.lockPushToken(client, dto.fcm_token);

      await client.query(
        `
          INSERT INTO device_installations (
            installation_id,
            installation_token_hash,
            platform,
            locale,
            app_version,
            app_build,
            device_model,
            notifications_enabled,
            android_id,
            status,
            created_at,
            last_seen_at
          ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, 'active', $10, $10)
        `,
        [
          installationId,
          this.hashToken(installationToken),
          dto.platform,
          dto.locale,
          dto.app_version,
          dto.app_build,
          dto.device_model,
          dto.notifications_enabled ?? true,
          dto.android_id ?? null,
          now,
        ],
      );

      await this.reclaimInstallationsByAndroidIdWithClient(
        client,
        installationId,
        dto.android_id,
        now,
      );

      await this.persistPushToken(client, installationId, dto.fcm_token, now);
    });

    return {
      installation_id: installationId,
      installation_token: installationToken,
      locale: dto.locale,
      server_time: now,
      push_defaults: {
        notify_on_start: true,
        notify_on_end: true,
      },
    };
  }

  async update(token: string, dto: UpdateInstallationDto) {
    const installation = await this.requireByToken(token);
    const now = TimeUtil.getNowInKyiv();

    await this.databaseService.query(
      `
        UPDATE device_installations
        SET app_version = COALESCE($2, app_version),
            app_build = COALESCE($3, app_build),
            notifications_enabled = COALESCE($4, notifications_enabled),
            last_seen_at = $5
        WHERE installation_id = $1
      `,
      [
        installation.installation_id,
        dto.app_version ?? null,
        dto.app_build ?? null,
        dto.notifications_enabled ?? null,
        now,
      ],
    );

    return {
      installation_id: installation.installation_id,
      updated_at: now,
    };
  }

  async updatePushToken(token: string, fcmToken: string) {
    const installation = await this.requireByToken(token);
    const now = TimeUtil.getNowInKyiv();

    if (!fcmToken.trim()) {
      throw new BadRequestException('FCM token не може бути порожнім.');
    }

    await this.databaseService.withTransaction(async (client) => {
      await this.lockPushToken(client, fcmToken);

      // Re-check under the lock: while this request waited, a concurrent registration
      // with the same token may have marked this installation 'replaced'. Then the token
      // must stay with the new installation instead of being handed back here.
      const touched = await client.query(
        `
          UPDATE device_installations
          SET last_seen_at = $2
          WHERE installation_id = $1
            AND status = 'active'
        `,
        [installation.installation_id, now],
      );
      if (touched.rowCount === 0) {
        throw new UnauthorizedException('Встановлення не знайдено.');
      }

      await this.persistPushToken(
        client,
        installation.installation_id,
        fcmToken,
        now,
      );
    });

    return {
      token_status: 'updated',
      updated_at: now,
    };
  }

  async requireByToken(token: string): Promise<InstallationIdentity> {
    this.ensureDatabaseConfigured();

    if (!token.trim()) {
      throw new UnauthorizedException('Невірний токен встановлення.');
    }

    const result = await this.databaseService.query<InstallationIdentity>(
      `
        SELECT installation_id,
               platform,
               locale,
               app_version,
               app_build,
               device_model,
               notifications_enabled,
               status,
               android_id,
               last_seen_at::text
        FROM device_installations
        WHERE installation_token_hash = $1
          AND status = 'active'
        LIMIT 1
      `,
      [this.hashToken(token)],
    );

    if (result.rowCount === 0) {
      throw new UnauthorizedException('Встановлення не знайдено.');
    }

    return result.rows[0];
  }

  /**
   * Serializes transactions that touch the same FCM token. The app can send two
   * registrations with one token almost at once; without this both see "no token
   * yet", and the second fails on the fcm_token unique index or on a deadlock.
   * Transaction-scoped: released on COMMIT/ROLLBACK. Re-entrant within a transaction.
   * Callers should take it before any row locks (first statement of the transaction).
   */
  private async lockPushToken(client: PoolClient, fcmToken: string | null | undefined) {
    const normalizedToken = fcmToken?.trim();
    if (!normalizedToken) {
      return;
    }

    await client.query(
      `SELECT pg_advisory_xact_lock(hashtextextended($1, 0))`,
      [`device_push_tokens.fcm_token:${normalizedToken}`],
    );
  }

  private async persistPushToken(
    client: PoolClient,
    installationId: string,
    fcmToken: string,
    now: string,
  ) {
    const normalizedToken = fcmToken.trim();
    if (!normalizedToken) {
      return;
    }

    // No-op if the caller already holds it; guarantees the lock for any future caller.
    await this.lockPushToken(client, normalizedToken);

    // `is_active = TRUE` matches the partial index idx_device_push_tokens_installation_active:
    // without it this ran a seq scan over the whole table on every registration
    // (44% of alerts_ua DB time), and also rewrote rows that were already inactive.
    await client.query(
      `
        UPDATE device_push_tokens
        SET is_active = FALSE
        WHERE installation_id = $1
          AND is_active = TRUE
          AND fcm_token <> $2
      `,
      [installationId, normalizedToken],
    );

    const existingTokenResult = await client.query<{ installation_id: string }>(
      `
        SELECT installation_id
        FROM device_push_tokens
        WHERE fcm_token = $1
        FOR UPDATE
      `,
      [normalizedToken],
    );

    const oldInstallationId = existingTokenResult.rows[0]?.installation_id;
    if (oldInstallationId && oldInstallationId !== installationId) {
      // The FCM token is being reclaimed by a new installation (e.g. app reinstall).
      // The FCM token physically belongs to a single device, so the subscriptions
      // follow the token (an old installation may have android_id = NULL from before
      // the column existed), and the old installation is marked replaced.
      await client.query(
        `
          UPDATE subscriptions
          SET installation_id = $1
          WHERE installation_id = $2
        `,
        [installationId, oldInstallationId],
      );

      await client.query(
        `UPDATE device_installations SET status = 'replaced' WHERE installation_id = $1`,
        [oldInstallationId],
      );
    }

    // Upsert: even if the token row appeared after the SELECT above (a writer that
    // bypassed the advisory lock), this does not fail on the fcm_token unique index.
    await client.query(
      `
        INSERT INTO device_push_tokens (
          token_id,
          installation_id,
          fcm_token,
          is_active,
          last_seen_at,
          last_success_at,
          last_error_at,
          last_error_code
        ) VALUES ($1, $2, $3, TRUE, $4, NULL, NULL, NULL)
        ON CONFLICT (fcm_token) DO UPDATE
        SET installation_id = EXCLUDED.installation_id,
            is_active = TRUE,
            last_seen_at = EXCLUDED.last_seen_at,
            last_error_at = NULL,
            last_error_code = NULL
      `,
      [randomUUID(), installationId, normalizedToken, now],
    );
  }

  /**
   * Self-heal for duplicate/orphaned installations sharing an android_id:
   * backfills android_id on the current installation (pre-android_id installations have NULL)
   * and migrates subscriptions from older active installations of the same device,
   * marking those replaced. Called lazily whenever an app contacts the API with a valid token.
   */
  async reclaimInstallationsByAndroidId(
    currentInstallationId: string,
    androidId: string | null | undefined,
  ): Promise<void> {
    if (!this.isUsableAndroidId(androidId)) {
      return;
    }
    const now = TimeUtil.getNowInKyiv();
    await this.databaseService.withTransaction(async (client) => {
      await this.reclaimInstallationsByAndroidIdWithClient(
        client,
        currentInstallationId,
        androidId,
        now,
      );
    });
  }

  async reclaimInstallationsByAndroidIdWithClient(
    client: PoolClient,
    currentInstallationId: string,
    androidId: string | null | undefined,
    now: string,
  ): Promise<void> {
    if (!this.isUsableAndroidId(androidId)) {
      return;
    }
    const normalizedAndroidId = (androidId as string).trim();

    await client.query(
      `
        UPDATE device_installations
        SET android_id = $1, last_seen_at = $3
        WHERE installation_id = $2
          AND android_id IS NULL
      `,
      [normalizedAndroidId, currentInstallationId, now],
    );

    const duplicates = await client.query<{ installation_id: string }>(
      `
        SELECT di.installation_id
        FROM device_installations di
        WHERE di.android_id = $1
          AND di.status = 'active'
          AND di.installation_id <> $2
          AND di.created_at < (
            SELECT created_at FROM device_installations WHERE installation_id = $2
          )
        FOR UPDATE
      `,
      [normalizedAndroidId, currentInstallationId],
    );

    for (const duplicate of duplicates.rows) {
      await client.query(
        `
          UPDATE subscriptions
          SET installation_id = $1
          WHERE installation_id = $2
        `,
        [currentInstallationId, duplicate.installation_id],
      );
      await client.query(
        `
          UPDATE device_installations
          SET status = 'replaced'
          WHERE installation_id = $1
        `,
        [duplicate.installation_id],
      );
    }
  }

  private isUsableAndroidId(androidId: string | null | undefined): boolean {
    const normalized = androidId?.trim();
    // 9774d56d682e5494 is the well-known constant ANDROID_ID of legacy emulators —
    // reclaiming by it would merge unrelated emulator installations into one.
    return !!normalized && normalized !== '9774d56d682e5494';
  }

  private ensureDatabaseConfigured() {
    if (!this.databaseService.isConfigured()) {
      throw new Error('DATABASE_URL is not configured.');
    }
  }

  private hashToken(token: string) {
    return createHash('sha256').update(token).digest('hex');
  }
}
