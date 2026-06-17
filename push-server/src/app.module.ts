import { Module } from '@nestjs/common';
import { ConfigModule } from '@nestjs/config';
import { TerminusModule } from '@nestjs/terminus';
import { PushModule } from './push/push.module';
import { KafkaModule } from './kafka/kafka.module';
import { MqttModule } from './mqtt/mqtt.module';
import { DeviceModule } from './device/device.module';
import { HealthController } from './health/health.controller';

@Module({
  imports: [
    ConfigModule.forRoot({ isGlobal: true, envFilePath: '.env' }),
    TerminusModule,
    MqttModule,
    DeviceModule,
    KafkaModule,
    PushModule,
  ],
  controllers: [HealthController],
})
export class AppModule {}
