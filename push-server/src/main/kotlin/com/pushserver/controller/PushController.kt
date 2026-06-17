package com.pushserver.controller

import com.pushserver.model.*
import com.pushserver.service.DeviceRegistryService
import com.pushserver.service.PushService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import kotlinx.coroutines.runBlocking
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.*

@RestController
@RequestMapping("/api/v1/push")
@Tag(name = "Push API", description = "MQTT Push 전송 API")
class PushController(
    private val pushService: PushService,
    private val deviceRegistryService: DeviceRegistryService
) {

    @PostMapping("/unicast")
    @Operation(summary = "단건 Push", description = "특정 단말에 알림/알람 전송")
    fun unicast(@RequestBody request: UnicastPushRequest): ResponseEntity<PushResponse> {
        val result = runBlocking { pushService.sendUnicast(request) }
        return ResponseEntity.ok(result)
    }

    @PostMapping("/multicast")
    @Operation(summary = "다건 Push", description = "여러 단말에 동시 전송")
    fun multicast(@RequestBody request: MulticastPushRequest): ResponseEntity<PushResponse> {
        val result = runBlocking { pushService.sendMulticast(request) }
        return ResponseEntity.ok(result)
    }

    @PostMapping("/group/{groupId}")
    @Operation(summary = "그룹 Push")
    fun groupPush(
        @PathVariable groupId: String,
        @RequestBody payload: PushPayload
    ): ResponseEntity<PushResponse> {
        val result = runBlocking {
            pushService.sendGroupPush(GroupPushRequest(groupId, payload))
        }
        return ResponseEntity.ok(result)
    }

    @PostMapping("/broadcast")
    @Operation(summary = "전체 브로드캐스트")
    fun broadcast(@RequestBody request: BroadcastPushRequest): ResponseEntity<PushResponse> {
        val result = runBlocking { pushService.sendBroadcast(request) }
        return ResponseEntity.ok(result)
    }

    @PostMapping("/alarm/{deviceId}")
    @Operation(summary = "알람 전송", description = "높은 우선순위 알람 (QoS 2)")
    fun alarm(
        @PathVariable deviceId: String,
        @RequestBody payload: PushPayload
    ): ResponseEntity<PushResponse> {
        val result = runBlocking { pushService.sendAlarm(deviceId, payload) }
        return ResponseEntity.ok(result)
    }

    @GetMapping("/device/{deviceId}/status")
    @Operation(summary = "단말 연결 상태 조회")
    fun deviceStatus(@PathVariable deviceId: String): ResponseEntity<Any> {
        val session = runBlocking { deviceRegistryService.getDevice(deviceId) }
        return if (session != null) ResponseEntity.ok(session)
        else ResponseEntity.notFound().build()
    }

    @GetMapping("/stats")
    @Operation(summary = "Push 서비스 통계")
    fun stats(): ResponseEntity<Map<String, Any>> {
        val connectedCount = runBlocking { deviceRegistryService.getConnectedDeviceCount() }
        return ResponseEntity.ok(mapOf(
            "connectedDevices" to connectedCount,
            "status" to "running"
        ))
    }
}
