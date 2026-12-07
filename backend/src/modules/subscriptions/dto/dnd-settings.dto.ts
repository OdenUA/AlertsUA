import { IsBoolean, IsInt, IsOptional, IsTimeZone, Max, Min } from 'class-validator';

/**
 * «Не турбувати» for every subscription of the calling installation
 * (`PUT /subscriptions/dnd`). Omitted fields keep their stored values.
 */
export class DndSettingsDto {
  @IsBoolean()
  dnd_enabled!: boolean;

  @IsOptional()
  @IsInt()
  @Min(0)
  @Max(1439)
  dnd_start_minute?: number;

  @IsOptional()
  @IsInt()
  @Min(0)
  @Max(1439)
  dnd_end_minute?: number;

  @IsOptional()
  @IsTimeZone()
  dnd_timezone?: string;
}
