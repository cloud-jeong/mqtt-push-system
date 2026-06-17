import { Injectable, Logger, OnModuleDestroy, OnModuleInit } from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { Consumer, Kafka, EachMessagePayload } from 'kafkajs';
import { KafkaPushMessage, TargetType, PushType } from '../common/dto';
import { MqttService } from '../mqtt/mqtt.service';

@Injectable()
export class KafkaConsumerService implements OnModuleInit, OnModuleDestroy {
  private readonly logger = new Logger(KafkaConsumerService.name);
  private consumers: Consumer[] = [];

  constructor(
    private readonly config: ConfigService,
    private readonly mqttService: MqttService,
  ) {}

  async onModuleInit() {
    const kafka = new Kafka({
      clientId: `${this.config.get('KAFKA_CLIENT_ID', 'push-server')}-consumer`,
      brokers: this.config.get<string>('KAFKA_BROKERS', 'localhost:9092').split(','),
    });

    // ── 유니캐스트/멀티캐스트 컨슈머 ─────────────────────
    await this.startConsumer(kafka, {
      groupId: 'push-unicast-group',
      topic: this.config.get('KAFKA_TOPIC_UNICAST', 'push-unicast'),
      handler: this.handleUnicast.bind(this),
    });

    // ── 브로드캐스트 컨슈머 ───────────────────────────────
    await this.startConsumer(kafka, {
      groupId: 'push-broadcast-group',
      topic: this.config.get('KAFKA_TOPIC_BROADCAST', 'push-broadcast'),
      handler: this.handleBroadcast.bind(this),
    });

    // ── 그룹 push 컨슈머 ──────────────────────────────────
    await this.startConsumer(kafka, {
      groupId: 'push-group-group',
      topic: this.config.get('KAFKA_TOPIC_GROUP', 'push-group'),
      handler: this.handleGroup.bind(this),
    });

    this.logger.log('Kafka Consumer 3개 시작 완료');
  }

  private async startConsumer(
    kafka: Kafka,
    opts: { groupId: string; topic: string; handler: (msg: KafkaPushMessage) => void },
  ) {
    const consumer = kafka.consumer({ groupId: opts.groupId });
    await consumer.connect();
    await consumer.subscribe({ topic: opts.topic, fromBeginning: false });
    await consumer.run({
      autoCommit: true,
      eachMessage: async ({ message }: EachMessagePayload) => {
        try {
          const parsed: KafkaPushMessage = JSON.parse(message.value?.toString() ?? '{}');
          opts.handler(parsed);
        } catch (err) {
          this.logger.error(`메시지 파싱 오류: ${err.message}`);
        }
      },
    });
    this.consumers.push(consumer);
  }

  // ── 핸들러: 유니캐스트 / 멀티캐스트 ─────────────────
  private handleUnicast(msg: KafkaPushMessage) {
    const { target, payload } = msg;
    this.logger.debug(`유니캐스트 처리: ${msg.messageId}`);

    if (target.type === TargetType.UNICAST && target.deviceId) {
      payload.type === PushType.ALARM
        ? this.mqttService.publishAlarm(target.deviceId, payload)
        : this.mqttService.publishToDevice(target.deviceId, payload);

    } else if (target.type === TargetType.MULTICAST && target.deviceIds) {
      for (const deviceId of target.deviceIds) {
        this.mqttService.publishToDevice(deviceId, payload);
      }
    }
  }

  // ── 핸들러: 브로드캐스트 ─────────────────────────────
  private handleBroadcast(msg: KafkaPushMessage) {
    this.logger.debug(`브로드캐스트 처리: ${msg.messageId}`);
    this.mqttService.publishBroadcast(msg.payload);
  }

  // ── 핸들러: 그룹 push ────────────────────────────────
  private handleGroup(msg: KafkaPushMessage) {
    const groupId = msg.target.groupId;
    if (!groupId) return;
    this.logger.debug(`그룹 push 처리: ${msg.messageId}, groupId=${groupId}`);
    this.mqttService.publishToGroup(groupId, msg.payload);
  }

  async onModuleDestroy() {
    for (const consumer of this.consumers) {
      await consumer.disconnect();
    }
  }
}
