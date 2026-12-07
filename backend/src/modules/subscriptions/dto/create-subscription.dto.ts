import {
  IsBoolean,
  IsInt,
  IsLatitude,
  IsLongitude,
  IsOptional,
  IsString,
  IsTimeZone,
  Max,
  MaxLength,
  Min,
} from 'class-validator';

export class CreateSubscriptionDto {
  @IsOptional()
  @IsString()
  @MaxLength(120)
  label_user?: string;

  @IsLatitude()
  latitude!: number;

  @IsLongitude()
  longitude!: number;

  @IsBoolean()
  notify_on_start!: boolean;

  @IsBoolean()
  notify_on_end!: boolean;

  @IsOptional()
  @IsBoolean()
  dnd_enabled?: boolean;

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
