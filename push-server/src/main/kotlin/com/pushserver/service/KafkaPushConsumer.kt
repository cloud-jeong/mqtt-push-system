package com.pushserver.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.pushserver.model.KafkaPushMessage
import com.pushserver.model.TargetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.apache.kafka.clients.consumer.ConsumerRecord
import org.slf4j.LoggerFactory
import org.springframework.kafka.annotation.KafkaListener
import org.springframework.kafka.support.Acknowledgment
import org.springframework.stereotype.Service

@Service
class KafkaPushConsumer(
    private val mqttPublisher: MqttPublisherService,
    private val deviceRegistryService: DeviceRegistryService,
    private val objectMapper: ObjectMapper
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val scope = CoroutineScope(Dispatchers.IO)

    // ── 유니캐스트/멀티캐스트 소비 ───────────────────────
    @KafkaListener(
        topics = ["\${kafka.topics.unicast}"],
        groupId = "push-unicast-group",
        concurrency = "4"   // 파티션 병렬 처리
    )
    fun consumeUnicast(record: ConsumerRecord<String, String>, ack: Acknowledgment) {
        scope.launch {
            try {
                val message = objectMapper.readValue(record.value(), KafkaPushMessage::class.java)
                log.info("유니캐스트 수신: messageId=${message.messageId}, target=${message.target.deviceId}")

                when (message.target.type) {
                    TargetType.UNICAST -> {
                        message.target.deviceId?.let { deviceId ->
                            val isAlarm = message.payload.type.name == "ALARM"
                            if (isAlarm) mqttPublisher.publishAlarm(deviceId, message.payload)
                            else mqttPublisher.publishToDevice(deviceId, message.payload)
                        }
                    }
                    TargetType.MULTICAST -> {
                        message.target.deviceIds?.forEach { deviceId ->
                            mqttPublisher.publishToDevice(deviceId, message.payload)
                        }
                    }
                    else -> log.warn("잘못된 타겟 타입: ${message.target.type}")
                }
                ack.acknowledge()
            } catch (e: Exception) {
                log.error("유니캐스트 처리 실패: ${e.message}", e)
                // 실패 시 ack 안 함 → Kafka가 재처리
            }
        }
    }

    // ── 브로드캐스트 소비 ─────────────────────────────────
    @KafkaListener(
        topics = ["\${kafka.topics.broadcast}"],
        groupId = "push-broadcast-group",
        concurrency = "2"
    )
    fun consumeBroadcast(record: ConsumerRecord<String, String>, ack: Acknowledgment) {
        scope.launch {
            try {
                val message = objectMapper.readValue(record.value(), KafkaPushMessage::class.java)
                log.info("브로드캐스트 수신: messageId=${message.messageId}")
                mqttPublisher.publishBroadcast(message.payload)
                ack.acknowledge()
            } catch (e: Exception) {
                log.error("브로드캐스트 처리 실패: ${e.message}", e)
            }
        }
    }

    // ── 그룹 push 소비 ────────────────────────────────────
    @KafkaListener(
        topics = ["\${kafka.topics.group}"],
        groupId = "push-group-group",
        concurrency = "4"
    )
    fun consumeGroup(record: ConsumerRecord<String, String>, ack: Acknowledgment) {
        scope.launch {
            try {
                val message = objectMapper.readValue(record.value(), KafkaPushMessage::class.java)
                val groupId = message.target.groupId ?: return@launch
                log.info("그룹 push 수신: messageId=${message.messageId}, groupId=$groupId")
                mqttPublisher.publishToGroup(groupId, message.payload)
                ack.acknowledge()
            } catch (e: Exception) {
                log.error("그룹 push 처리 실패: ${e.message}", e)
            }
        }
    }
}
