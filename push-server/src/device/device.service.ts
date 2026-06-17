import { Injectable, Logger, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import Redis from 'ioredis';
import { DeviceSession } from '../common/dto';

@Injectable()
export class DeviceService implements OnModuleInit, OnModuleDestroy {
  private readonly logger = new Logger(DeviceService.name);
  private redis: Redis;
  private readonly SESSION_TTL = 60 * 60 * 25; // 25시간

  constructor(private readonly config: ConfigService) {}

  onModuleInit() {
    this.redis = new Redis({
      host: this.config.get<string>('REDIS_HOST', 'localhost'),
      port: this.config.get<number>('REDIS_PORT', 6379),
      retryStrategy: (times) => Math.min(times * 200, 5000),
    });
    this.redis.on('connect', () => this.logger.log('Redis 연결 성공'));
    this.redis.on('error', (err) => this.logger.error(`Redis 오류: ${err.message}`));
  }

  // ── 디바이스 등록 ─────────────────────────────────────
  async register(deviceId: string, brokerNode = 'emqx', metadata: Record<string, string> = {}): Promise<void> {
    const session: DeviceSession = {
      deviceId,
      connectedAt: new Date().toISOString(),
      lastSeen: new Date().toISOString(),
      brokerNode,
      metadata,
    };
    await this.redis.setex(`device:session:${deviceId}`, this.SESSION_TTL, JSON.stringify(session));
  }

  // ── 세션 조회 ─────────────────────────────────────────
  async getSession(deviceId: string): Promise<DeviceSession | null> {
    const raw = await this.redis.get(`device:session:${deviceId}`);
    return raw ? JSON.parse(raw) : null;
  }

  // ── 연결 해제 ─────────────────────────────────────────
  async unregister(deviceId: string): Promise<void> {
    await this.redis.del(`device:session:${deviceId}`);
  }

  // ── 그룹 관리 ─────────────────────────────────────────
  async addToGroup(groupId: string, deviceId: string): Promise<void> {
    await this.redis.sadd(`group:devices:${groupId}`, deviceId);
  }

  async removeFromGroup(groupId: string, deviceId: string): Promise<void> {
    await this.redis.srem(`group:devices:${groupId}`, deviceId);
  }

  async getGroupDevices(groupId: string): Promise<string[]> {
    return this.redis.smembers(`group:devices:${groupId}`);
  }

  // ── 통계 ──────────────────────────────────────────────
  async getConnectedCount(): Promise<number> {
    const keys = await this.redis.keys('device:session:*');
    return keys.length;
  }

  onModuleDestroy() {
    this.redis?.disconnect();
  }
}
