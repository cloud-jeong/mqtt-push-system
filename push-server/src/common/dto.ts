import { ApiProperty, ApiPropertyOptional } from '@nestjs/swagger';
import {
  IsString, IsEnum, IsOptional, IsArray,
  IsNumber, IsObject, ValidateNested, IsNotEmpty,
} from 'class-validator';
import { Type } from 'class-transformer';

// ── Enums ─────────────────────────────────────────────────
export enum PushType {
  ALARM        = 'ALARM',
  NOTIFICATION = 'NOTIFICATION',
  SILENT       = 'SILENT',
  COMMAND      = 'COMMAND',
}

export enum PushPriority {
  HIGH   = 'HIGH',
  NORMAL = 'NORMAL',
  LOW    = 'LOW',
}

export enum TargetType {
  UNICAST   = 'UNICAST',
  MULTICAST = 'MULTICAST',
  GROUP     = 'GROUP',
  BROADCAST = 'BROADCAST',
}

// ── Push Payload ──────────────────────────────────────────
export class PushPayloadDto {
  @ApiProperty({ example: '긴급 알람' })
  @IsString() @IsNotEmpty()
  title: string;

  @ApiProperty({ example: '즉시 확인하세요' })
  @IsString() @IsNotEmpty()
  body: string;

  @ApiPropertyOptional({ enum: PushType, default: PushType.NOTIFICATION })
  @IsEnum(PushType) @IsOptional()
  type?: PushType = PushType.NOTIFICATION;

  @ApiPropertyOptional({ enum: PushPriority, default: PushPriority.NORMAL })
  @IsEnum(PushPriority) @IsOptional()
  priority?: PushPriority = PushPriority.NORMAL;

  @ApiPropertyOptional({ example: { key: 'value' } })
  @IsObject() @IsOptional()
  data?: Record<string, string>;

  @ApiPropertyOptional({ example: 'default' })
  @IsString() @IsOptional()
  sound?: string = 'default';

  @ApiPropertyOptional({ example: 1 })
  @IsNumber() @IsOptional()
  badge?: number;

  @ApiPropertyOptional()
  @IsString() @IsOptional()
  imageUrl?: string;

  @ApiPropertyOptional()
  @IsString() @IsOptional()
  actionUrl?: string;

  @ApiPropertyOptional({ default: 86400 })
  @IsNumber() @IsOptional()
  ttl?: number = 86400;
}

// ── Request DTOs ──────────────────────────────────────────
export class UnicastPushRequest {
  @ApiProperty({ example: 'device-uuid-1234' })
  @IsString() @IsNotEmpty()
  deviceId: string;

  @ApiProperty()
  @ValidateNested() @Type(() => PushPayloadDto)
  payload: PushPayloadDto;
}

export class MulticastPushRequest {
  @ApiProperty({ example: ['device-1', 'device-2'] })
  @IsArray() @IsString({ each: true })
  deviceIds: string[];

  @ApiProperty()
  @ValidateNested() @Type(() => PushPayloadDto)
  payload: PushPayloadDto;
}

export class GroupPushRequest {
  @ApiProperty()
  @ValidateNested() @Type(() => PushPayloadDto)
  payload: PushPayloadDto;
}

export class BroadcastPushRequest {
  @ApiProperty()
  @ValidateNested() @Type(() => PushPayloadDto)
  payload: PushPayloadDto;
}

// ── Kafka Message ─────────────────────────────────────────
export interface KafkaPushMessage {
  messageId: string;
  target: {
    type: TargetType;
    deviceId?: string;
    deviceIds?: string[];
    groupId?: string;
  };
  payload: PushPayloadDto;
  createdAt: string;
}

// ── Response ──────────────────────────────────────────────
export class PushResponse {
  @ApiProperty() messageId: string;
  @ApiProperty() status: string;
  @ApiPropertyOptional() targetCount?: number;
  @ApiPropertyOptional() message?: string;
}

// ── Device Session ────────────────────────────────────────
export interface DeviceSession {
  deviceId: string;
  connectedAt: string;
  lastSeen: string;
  brokerNode: string;
  metadata?: Record<string, string>;
}
