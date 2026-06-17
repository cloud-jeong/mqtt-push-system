package com.pushserver.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.hivemq.client.mqtt.MqttGlobalPublishFilter
import com.hivemq.client.mqtt.datatypes.MqttQos
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient
import com.hivemq.client.mqtt.mqtt5.Mqtt5Client
import com.hivemq.client.mqtt.mqtt5.message.publish.Mqtt5Publish
import com.pushserver.config.MqttProperties
import com.pushserver.model.PushPayload
import jakarta.annotation.PostConstruct
import jakarta.annotation.PreDestroy
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.TimeUnit

@Service
class MqttPublisherService(
    private val mqttProps: MqttProperties,
    private val objectMapper: ObjectMapper
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private lateinit var mqttClient: Mqtt5AsyncClient

    @PostConstruct
    fun connect() {
        val uri = URI(mqttProps.brokerUrl)
        mqttClient = Mqtt5Client.builder()
            .identifier("push-server-${UUID.randomUUID()}")
            .serverHost(uri.host)
            .serverPort(uri.port.takeIf { it > 0 } ?: 1883)
            .simpleAuth()
                .username(mqttProps.username)
                .password(mqttProps.password.toByteArray())
                .applySimpleAuth()
            .automaticReconnect()
                .initialDelay(1, TimeUnit.SECONDS)
                .maxDelay(30, TimeUnit.SECONDS)
                .applyAutomaticReconnect()
            .buildAsync()

        mqttClient.connect()
            .whenComplete { _, throwable ->
                if (throwable != null) {
                    log.error("MQTT 연결 실패: ${throwable.message}")
                } else {
                    log.info("MQTT 브로커 연결 성공: ${mqttProps.brokerUrl}")
                }
            }
    }

    // ── 유니캐스트: 특정 단말에 전송 ──────────────────────
    fun publishToDevice(deviceId: String, payload: PushPayload) {
        val topic = "push/device/$deviceId"
        publish(topic, payload, MqttQos.AT_LEAST_ONCE)
    }

    // ── 브로드캐스트: 전체 단말에 전송 ───────────────────
    fun publishBroadcast(payload: PushPayload) {
        val topic = "push/broadcast"
        publish(topic, payload, MqttQos.AT_LEAST_ONCE)
    }

    // ── 그룹 push ─────────────────────────────────────────
    fun publishToGroup(groupId: String, payload: PushPayload) {
        val topic = "push/group/$groupId"
        publish(topic, payload, MqttQos.AT_LEAST_ONCE)
    }

    // ── 알람 전송 (QoS 2, 정확히 1회 보장) ───────────────
    fun publishAlarm(deviceId: String, payload: PushPayload) {
        val topic = "push/alarm/$deviceId"
        publish(topic, payload, MqttQos.EXACTLY_ONCE)
    }

    // ── 내부 공통 발행 메서드 ─────────────────────────────
    private fun publish(topic: String, payload: PushPayload, qos: MqttQos) {
        if (!mqttClient.state.isConnected) {
            log.warn("MQTT 미연결 상태. topic=$topic 발행 스킵")
            return
        }
        val jsonBytes = objectMapper.writeValueAsBytes(payload)
        mqttClient.publishWith()
            .topic(topic)
            .payload(jsonBytes)
            .qos(qos)
            .retain(false)
            .send()
            .whenComplete { _, err ->
                if (err != null) log.error("MQTT 발행 실패: topic=$topic, err=${err.message}")
                else log.debug("MQTT 발행 성공: topic=$topic, size=${jsonBytes.size}B")
            }
    }

    @PreDestroy
    fun disconnect() {
        if (::mqttClient.isInitialized) {
            mqttClient.disconnect()
            log.info("MQTT 연결 종료")
        }
    }
}
