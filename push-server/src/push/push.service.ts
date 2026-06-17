import { Injectable, Logger } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { Kafka, Producer, Partitioners } from 'kafkajs';
import { v4 as uuidv4 } from 'uuid';
import {
  BroadcastPushRequest, GroupPushRequest,
  KafkaPushMessage, MulticastPushRequest,
  PushPayloadDto, PushPriority, PushResponse,
  PushType, TargetType, UnicastPushRequest,
} from '../common/dto';

@Injectable()
export class PushService {
  private readonly logger = new Logger(PushService.name);
  private producer: Producer;

  constructor(private readonly config: ConfigService) {}

  async onModuleInit() {
    const kafka = new Kafka({
      clientId: this.config.get('KAFKA_CLIENT_ID', 'push-server'),
      brokers: this.config.get<string>('KAFKA_BROKERS', 'localhost:9092').split(','),
      retry: { retries: 5, initialRetryTime: 300 },
    });
    this.producer = kafka.producer({
      createPartitioner: Partitioners.LegacyPartitioner,
      allowAutoTopicCreation: false,
    });
    await this.producer.connect();
    this.logger.log('Kafka Producer 연결 성공');
  }

  // ── 유니캐스트 ────────────────────────────────────────
  async sendUnicast(req: UnicastPushRequest): Promise<PushResponse> {
    const messageId = uuidv4();
    await this.sendToKafka(
      this.config.get('KAFKA_TOPIC_UNICAST', 'push-unicast'),
      messageId,
      { messageId, target: { type: TargetType.UNICAST, deviceId: req.deviceId }, payload: req.payload, createdAt: new Date().toISOString() },
    );
    this.logger.log(`유니캐스트: deviceId=${req.deviceId}, type=${req.payload.type}`);
    return { messageId, status: 'QUEUED', targetCount: 1 };
  }

  // ── 멀티캐스트 ────────────────────────────────────────
  async sendMulticast(req: MulticastPushRequest): Promise<PushResponse> {
    const messageId = uuidv4();
    // 1000개씩 배치 분할
    const chunks = this.chunkArray(req.deviceIds, 1000);
    for (const chunk of chunks) {
      await this.sendToKafka(
        this.config.get('KAFKA_TOPIC_UNICAST', 'push-unicast'),
        messageId,
        { messageId, target: { type: TargetType.MULTICAST, deviceIds: chunk }, payload: req.payload, createdAt: new Date().toISOString() },
      );
    }
    this.logger.log(`멀티캐스트: count=${req.deviceIds.length}`);
    return { messageId, status: 'QUEUED', targetCount: req.deviceIds.length };
  }

  // ── 그룹 push ─────────────────────────────────────────
  async sendGroup(groupId: string, req: GroupPushRequest): Promise<PushResponse> {
    const messageId = uuidv4();
    await this.sendToKafka(
      this.config.get('KAFKA_TOPIC_GROUP', 'push-group'),
      messageId,
      { messageId, target: { type: TargetType.GROUP, groupId }, payload: req.payload, createdAt: new Date().toISOString() },
    );
    return { messageId, status: 'QUEUED' };
  }

  // ── 브로드캐스트 ──────────────────────────────────────
  async sendBroadcast(req: BroadcastPushRequest): Promise<PushResponse> {
    const messageId = uuidv4();
    await this.sendToKafka(
      this.config.get('KAFKA_TOPIC_BROADCAST', 'push-broadcast'),
      messageId,
      { messageId, target: { type: TargetType.BROADCAST }, payload: req.payload, createdAt: new Date().toISOString() },
    );
    this.logger.log(`브로드캐스트: messageId=${messageId}`);
    return { messageId, status: 'QUEUED' };
  }

  // ── 알람 (ALARM 타입 강제) ────────────────────────────
  async sendAlarm(deviceId: string, payload: PushPayloadDto): Promise<PushResponse> {
    return this.sendUnicast({
      deviceId,
      payload: { ...payload, type: PushType.ALARM, priority: PushPriority.HIGH },
    });
  }

  private async sendToKafka(topic: string, key: string, message: KafkaPushMessage): Promise<void> {
    try {
      await this.producer.send({
        topic,
        messages: [{ key, value: JSON.stringify(message) }],
      });
    } catch (err) {
      this.logger.error(`Kafka 전송 실패: ${topic} - ${err.message}`);
      throw err;
    }
  }

  private chunkArray<T>(arr: T[], size: number): T[][] {
    return Array.from({ length: Math.ceil(arr.length / size) }, (_, i) =>
      arr.slice(i * size, i * size + size));
  }

  async onModuleDestroy() {
    await this.producer?.disconnect();
  }
}
