import { Module } from '@nestjs/common';
import { PushController } from './push.controller';
import { PushService } from './push.service';
import { MqttModule } from '../mqtt/mqtt.module';
import { DeviceModule } from '../device/device.module';

@Module({
  imports: [MqttModule, DeviceModule],
  controllers: [PushController],
  providers: [PushService],
})
export class PushModule {}
