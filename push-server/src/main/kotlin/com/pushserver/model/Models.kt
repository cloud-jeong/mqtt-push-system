package com.pushserver.model

import com.fasterxml.jackson.annotation.JsonInclude
import java.time.Instant

// ── Push 메시지 타입 ──────────────────────────────────────
enum class PushType {
    ALARM,          // 알람 (소리/진동 포함, 높은 우선순위)
    NOTIFICATION,   // 일반 알림
    SILENT,         // 무음 데이터 메시지
    COMMAND         // 단말 제어 명령
}

enum class PushPriority { HIGH, NORMAL, LOW }

// ── Push 페이로드 ─────────────────────────────────────────
@JsonInclude(JsonInclude.Include.NON_NULL)
data class PushPayload(
    val title: String,
    val body: String,
    val type: PushType = PushType.NOTIFICATION,
    val priority: PushPriority = PushPriority.NORMAL,
    val data: Map<String, String>? = null,     // 추가 데이터
    val sound: String? = "default",
    val badge: Int? = null,
    val imageUrl: String? = null,
    val actionUrl: String? = null,
    val ttl: Int = 86400,                      // 초 단위 (기본 24시간)
    val timestamp: Instant = Instant.now()
)

// ── Push 요청 모델 ────────────────────────────────────────
data class UnicastPushRequest(
    val deviceId: String,
    val payload: PushPayload
)

data class MulticastPushRequest(
    val deviceIds: List<String>,
    val payload: PushPayload
)

data class GroupPushRequest(
    val groupId: String,
    val payload: PushPayload
)

data class BroadcastPushRequest(
    val payload: PushPayload
)

// ── Kafka 메시지 ──────────────────────────────────────────
data class KafkaPushMessage(
    val messageId: String,
    val target: PushTarget,
    val payload: PushPayload,
    val createdAt: Instant = Instant.now()
)

data class PushTarget(
    val type: TargetType,
    val deviceId: String? = null,
    val deviceIds: List<String>? = null,
    val groupId: String? = null
)

enum class TargetType { UNICAST, MULTICAST, GROUP, BROADCAST }

// ── 디바이스 세션 ─────────────────────────────────────────
data class DeviceSession(
    val deviceId: String,
    val connectedAt: Instant,
    val lastSeen: Instant,
    val brokerNode: String,
    val metadata: Map<String, String> = emptyMap()
)

// ── API 응답 ──────────────────────────────────────────────
data class PushResponse(
    val messageId: String,
    val status: String,
    val targetCount: Int? = null,
    val message: String? = null
)
