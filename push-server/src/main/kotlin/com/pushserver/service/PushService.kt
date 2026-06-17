package com.pushserver.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.pushserver.model.*
import org.slf4j.LoggerFactory
import org.springframework.kafka.core.KafkaTemplate
import org.springframework.stereotype.Service
import java.util.UUID

@Service
class PushService(
    private val kafkaTemplate: KafkaTemplate<String, String>,
    private val deviceRegistryService: DeviceRegistryService,
    private val objectMapper: ObjectMapper
) {
    private val log = LoggerFactory.getLogger(javaClass)

    // ── 단건 Push ─────────────────────────────────────────
    suspend fun sendUnicast(request: UnicastPushRequest): PushResponse {
        val messageId = UUID.randomUUID().toString()
        val kafkaMsg = KafkaPushMessage(
            messageId = messageId,
            target = PushTarget(type = TargetType.UNICAST, deviceId = request.deviceId),
            payload = request.payload
        )
        sendToKafka("push-unicast", messageId, kafkaMsg)
        log.info("유니캐스트 발송: deviceId=${request.deviceId}, type=${request.payload.type}")
        return PushResponse(messageId, "QUEUED", targetCount = 1)
    }

    // ── 다건 Push ─────────────────────────────────────────
    suspend fun sendMulticast(request: MulticastPushRequest): PushResponse {
        val messageId = UUID.randomUUID().toString()
        // 1000개씩 배치 분할
        request.deviceIds.chunked(1000).forEach { chunk ->
            val kafkaMsg = KafkaPushMessage(
                messageId = messageId,
                target = PushTarget(type = TargetType.MULTICAST, deviceIds = chunk),
                payload = request.payload
            )
            sendToKafka("push-unicast", messageId, kafkaMsg)
        }
        log.info("멀티캐스트 발송: count=${request.deviceIds.size}")
        return PushResponse(messageId, "QUEUED", targetCount = request.deviceIds.size)
    }

    // ── 그룹 Push ─────────────────────────────────────────
    suspend fun sendGroupPush(request: GroupPushRequest): PushResponse {
        val messageId = UUID.randomUUID().toString()
        val kafkaMsg = KafkaPushMessage(
            messageId = messageId,
            target = PushTarget(type = TargetType.GROUP, groupId = request.groupId),
            payload = request.payload
        )
        sendToKafka("push-group", messageId, kafkaMsg)
        return PushResponse(messageId, "QUEUED")
    }

    // ── 전체 브로드캐스트 ─────────────────────────────────
    suspend fun sendBroadcast(request: BroadcastPushRequest): PushResponse {
        val messageId = UUID.randomUUID().toString()
        val kafkaMsg = KafkaPushMessage(
            messageId = messageId,
            target = PushTarget(type = TargetType.BROADCAST),
            payload = request.payload
        )
        sendToKafka("push-broadcast", messageId, kafkaMsg)
        log.info("브로드캐스트 발송: messageId=$messageId")
        return PushResponse(messageId, "QUEUED")
    }

    // ── 알람 전송 (높은 우선순위, QoS 2) ─────────────────
    suspend fun sendAlarm(deviceId: String, payload: PushPayload): PushResponse {
        val alarmPayload = payload.copy(type = PushType.ALARM, priority = PushPriority.HIGH)
        return sendUnicast(UnicastPushRequest(deviceId, alarmPayload))
    }

    private fun sendToKafka(topic: String, key: String, message: KafkaPushMessage) {
        val json = objectMapper.writeValueAsString(message)
        kafkaTemplate.send(topic, key, json)
            .whenComplete { result, ex ->
                if (ex != null) log.error("Kafka 전송 실패: $ex")
                else log.debug("Kafka 전송 성공: offset=${result.recordMetadata.offset()}")
            }
    }
}
