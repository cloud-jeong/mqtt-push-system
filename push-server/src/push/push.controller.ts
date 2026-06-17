import {
  Body, Controller, Get, Param, Post, HttpCode, HttpStatus,
} from '@nestjs/common';
import { ApiOperation, ApiParam, ApiResponse, ApiTags } from '@nestjs/swagger';
import { PushService } from './push.service';
import { DeviceService } from '../device/device.service';
import { MqttService } from '../mqtt/mqtt.service';
import {
  BroadcastPushRequest, GroupPushRequest,
  MulticastPushRequest, PushPayloadDto,
  PushResponse, UnicastPushRequest,
} from '../common/dto';

@ApiTags('Push API')
@Controller('api/v1/push')
export class PushController {
  constructor(
    private readonly pushService: PushService,
    private readonly deviceService: DeviceService,
    private readonly mqttService: MqttService,
  ) {}

  @Post('unicast')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '단건 Push - 특정 단말에 알림 전송' })
  @ApiResponse({ status: 200, type: PushResponse })
  unicast(@Body() req: UnicastPushRequest): Promise<PushResponse> {
    return this.pushService.sendUnicast(req);
  }

  @Post('multicast')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '다건 Push - 여러 단말에 동시 전송' })
  @ApiResponse({ status: 200, type: PushResponse })
  multicast(@Body() req: MulticastPushRequest): Promise<PushResponse> {
    return this.pushService.sendMulticast(req);
  }

  @Post('group/:groupId')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '그룹 Push' })
  @ApiParam({ name: 'groupId', example: 'floor-3' })
  @ApiResponse({ status: 200, type: PushResponse })
  group(
    @Param('groupId') groupId: string,
    @Body() req: GroupPushRequest,
  ): Promise<PushResponse> {
    return this.pushService.sendGroup(groupId, req);
  }

  @Post('broadcast')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '전체 브로드캐스트' })
  @ApiResponse({ status: 200, type: PushResponse })
  broadcast(@Body() req: BroadcastPushRequest): Promise<PushResponse> {
    return this.pushService.sendBroadcast(req);
  }

  @Post('alarm/:deviceId')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '알람 전송 - QoS 2, 최우선 우선순위' })
  @ApiParam({ name: 'deviceId', example: 'device-uuid-1234' })
  @ApiResponse({ status: 200, type: PushResponse })
  alarm(
    @Param('deviceId') deviceId: string,
    @Body() payload: PushPayloadDto,
  ): Promise<PushResponse> {
    return this.pushService.sendAlarm(deviceId, payload);
  }

  // ── 디바이스 등록 (Android 앱 시작 시 호출) ──────────
  @Post('device/:deviceId/register')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '단말 등록' })
  async registerDevice(@Param('deviceId') deviceId: string): Promise<{ ok: boolean }> {
    await this.deviceService.register(deviceId);
    return { ok: true };
  }

  @Get('device/:deviceId/status')
  @ApiOperation({ summary: '단말 연결 상태 조회' })
  async deviceStatus(@Param('deviceId') deviceId: string) {
    const session = await this.deviceService.getSession(deviceId);
    return session ?? { connected: false };
  }

  @Post('device/:deviceId/group/:groupId')
  @HttpCode(HttpStatus.OK)
  @ApiOperation({ summary: '그룹에 단말 추가' })
  async addToGroup(
    @Param('deviceId') deviceId: string,
    @Param('groupId') groupId: string,
  ): Promise<{ ok: boolean }> {
    await this.deviceService.addToGroup(groupId, deviceId);
    return { ok: true };
  }

  @Get('stats')
  @ApiOperation({ summary: 'Push 서비스 통계' })
  async stats() {
    const connectedDevices = await this.deviceService.getConnectedCount();
    return {
      connectedDevices,
      mqttConnected: this.mqttService.isConnected,
      status: 'running',
      timestamp: new Date().toISOString(),
    };
  }
}
