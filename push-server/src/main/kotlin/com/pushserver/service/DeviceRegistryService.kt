package com.pushserver.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.pushserver.model.DeviceSession
import org.slf4j.LoggerFactory
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

@Service
class DeviceRegistryService(
    private val redisTemplate: ReactiveRedisTemplate<String, String>,
    private val objectMapper: ObjectMapper
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val SESSION_TTL = Duration.ofHours(25)  // 세션 TTL

    // ── 디바이스 등록/갱신 ────────────────────────────────
    suspend fun registerDevice(deviceId: String, brokerNode: String, metadata: Map<String, String> = emptyMap()) {
        val session = DeviceSession(
            deviceId = deviceId,
            connectedAt = Instant.now(),
            lastSeen = Instant.now(),
            brokerNode = brokerNode,
            metadata = metadata
        )
        val key = deviceKey(deviceId)
        val json = objectMapper.writeValueAsString(session)
        redisTemplate.opsForValue().set(key, json, SESSION_TTL).subscribe()
        log.debug("디바이스 등록: $deviceId")
    }

    // ── 디바이스 세션 조회 ────────────────────────────────
    suspend fun getDevice(deviceId: String): DeviceSession? {
        val json = redisTemplate.opsForValue().get(deviceKey(deviceId)).block()
            ?: return null
        return objectMapper.readValue(json, DeviceSession::class.java)
    }

    // ── 연결 해제 ─────────────────────────────────────────
    suspend fun unregisterDevice(deviceId: String) {
        redisTemplate.delete(deviceKey(deviceId)).subscribe()
        log.debug("디바이스 연결 해제: $deviceId")
    }

    // ── 그룹에 디바이스 추가 ─────────────────────────────
    suspend fun addToGroup(groupId: String, deviceId: String) {
        redisTemplate.opsForSet().add(groupKey(groupId), deviceId).subscribe()
    }

    // ── 그룹 디바이스 목록 조회 ──────────────────────────
    suspend fun getGroupDevices(groupId: String): Set<String> {
        return redisTemplate.opsForSet().members(groupKey(groupId)).collectList().block()
            ?.toSet() ?: emptySet()
    }

    // ── 연결된 단말 수 조회 ───────────────────────────────
    suspend fun getConnectedDeviceCount(): Long {
        return redisTemplate.keys("device:session:*").count().block() ?: 0L
    }

    private fun deviceKey(deviceId: String) = "device:session:$deviceId"
    private fun groupKey(groupId: String) = "group:devices:$groupId"
}
