import { Injectable, Logger, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import * as mqtt from 'mqtt';
import { MqttClient } from 'mqtt';
import { PushPayloadDto, PushType } from '../common/dto';

@Injectable()
export class MqttService implements OnModuleInit, OnModuleDestroy {
  private readonly logger = new Logger(MqttService.name);
  private client: MqttClient;

  constructor(private readonly config: ConfigService) {}

  onModuleInit() {
    const brokerUrl  = this.config.get<string>('MQTT_BROKER_URL', 'mqtt://localhost:1883');
    const username   = this.config.get<string>('MQTT_USERNAME', '');
    const password   = this.config.get<string>('MQTT_PASSWORD', '');
    const clientId   = `${this.config.get('MQTT_CLIENT_ID', 'push-server')}-${Date.now()}`;

    this.client = mqtt.connect(brokerUrl, {
      clientId,
      username,
      password,
      clean: false,
      reconnectPeriod: 3000,
      connectTimeout: 10_000,
      keepalive: 60,
    });

    this.client.on('connect', () =>
      this.logger.log(`MQTT 연결 성공: ${brokerUrl}`));
    this.client.on('reconnect', () =>
      this.logger.warn('MQTT 재연결 중...'));
    this.client.on('error', (err) =>
      this.logger.error(`MQTT 오류: ${err.message}`));
    this.client.on('offline', () =>
      this.logger.warn('MQTT 오프라인'));
  }

  // ── 단말별 알림 (QoS 1) ───────────────────────────────
  publishToDevice(deviceId: string, payload: PushPayloadDto): void {
    this.publish(`push/device/${deviceId}`, payload, 1);
  }

  // ── 알람 (QoS 2 - 정확히 1회 보장) ───────────────────
  publishAlarm(deviceId: string, payload: PushPayloadDto): void {
    this.publish(`push/alarm/${deviceId}`, payload, 2);
  }

  // ── 전체 브로드캐스트 (QoS 1) ────────────────────────
  publishBroadcast(payload: PushPayloadDto): void {
    this.publish('push/broadcast', payload, 1);
  }

  // ── 그룹 push (QoS 1) ─────────────────────────────────
  publishToGroup(groupId: string, payload: PushPayloadDto): void {
    this.publish(`push/group/${groupId}`, payload, 1);
  }

  private publish(topic: string, payload: PushPayloadDto, qos: 0 | 1 | 2): void {
    if (!this.client?.connected) {
      this.logger.warn(`MQTT 미연결 - 발행 스킵: ${topic}`);
      return;
    }
    const json = JSON.stringify({ ...payload, timestamp: new Date().toISOString() });
    this.client.publish(topic, json, { qos, retain: false }, (err) => {
      if (err) this.logger.error(`발행 실패: ${topic} - ${err.message}`);
      else      this.logger.debug(`발행 성공: ${topic} (${json.length}B, QoS${qos})`);
    });
  }

  get isConnected(): boolean {
    return this.client?.connected ?? false;
  }

  onModuleDestroy() {
    this.client?.end();
    this.logger.log('MQTT 연결 종료');
  }
}
