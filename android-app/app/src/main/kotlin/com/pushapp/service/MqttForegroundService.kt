package com.pushapp.service

import android.app.*
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.hivemq.client.mqtt.MqttGlobalPublishFilter
import com.hivemq.client.mqtt.datatypes.MqttQos
import com.hivemq.client.mqtt.mqtt5.Mqtt5AsyncClient
import com.hivemq.client.mqtt.mqtt5.Mqtt5Client
import com.hivemq.client.mqtt.mqtt5.message.publish.Mqtt5Publish
import com.pushapp.BuildConfig
import com.pushapp.R
import com.pushapp.data.PushMessage
import com.pushapp.data.PushType
import com.pushapp.data.repository.NotificationRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@AndroidEntryPoint
class MqttForegroundService : Service() {

    @Inject lateinit var notificationRepository: NotificationRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var mqttClient: Mqtt5AsyncClient? = null
    private var deviceId: String = ""

    companion object {
        const val CHANNEL_ID_SERVICE  = "mqtt_service_channel"
        const val CHANNEL_ID_PUSH     = "push_notification_channel"
        const val CHANNEL_ID_ALARM    = "alarm_channel"
        const val NOTIFICATION_ID_FG  = 1001
        const val ACTION_START        = "ACTION_START"
        const val ACTION_STOP         = "ACTION_STOP"
        const val EXTRA_DEVICE_ID     = "EXTRA_DEVICE_ID"

        // 앱 내 메시지 스트림 (ViewModel에서 collect)
        val messageFlow = MutableSharedFlow<PushMessage>(extraBufferCapacity = 100)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                deviceId = intent.getStringExtra(EXTRA_DEVICE_ID) ?: return START_STICKY
                startForeground(NOTIFICATION_ID_FG, buildForegroundNotification("연결 중..."))
                connectMqtt()
            }
            ACTION_STOP -> {
                disconnect()
                stopSelf()
            }
        }
        return START_STICKY  // 시스템이 종료해도 재시작
    }

    // ── MQTT 연결 ─────────────────────────────────────────
    private fun connectMqtt() {
        serviceScope.launch {
            val brokerUrl = BuildConfig.MQTT_BROKER_URL.removePrefix("tcp://")
            val host = brokerUrl.substringBefore(":")
            val port = brokerUrl.substringAfter(":").toIntOrNull() ?: 1883

            mqttClient = Mqtt5Client.builder()
                .identifier("android-$deviceId")
                .serverHost(host)
                .serverPort(port)
                .automaticReconnect()
                    .initialDelay(2, TimeUnit.SECONDS)
                    .maxDelay(60, TimeUnit.SECONDS)
                    .applyAutomaticReconnect()
                .addConnectedListener { onConnected() }
                .addDisconnectedListener { onDisconnected() }
                .buildAsync()

            mqttClient?.connect()
                ?.whenComplete { _, err ->
                    if (err != null) {
                        updateForegroundNotification("연결 실패 - 재시도 중")
                    }
                }
        }
    }

    // ── 연결 성공 시 토픽 구독 ────────────────────────────
    private fun onConnected() {
        updateForegroundNotification("연결됨 ✓")

        val client = mqttClient ?: return

        // 개인 알림 토픽
        client.subscribeWith()
            .topicFilter("push/device/$deviceId")
            .qos(MqttQos.AT_LEAST_ONCE)
            .send()

        // 알람 토픽 (QoS 2 - 정확히 1회)
        client.subscribeWith()
            .topicFilter("push/alarm/$deviceId")
            .qos(MqttQos.EXACTLY_ONCE)
            .send()

        // 브로드캐스트 토픽
        client.subscribeWith()
            .topicFilter("push/broadcast")
            .qos(MqttQos.AT_LEAST_ONCE)
            .send()

        // 메시지 수신 핸들러
        client.publishes(MqttGlobalPublishFilter.ALL) { publish ->
            handleIncomingMessage(publish)
        }
    }

    private fun onDisconnected() {
        updateForegroundNotification("연결 끊김 - 재연결 중...")
    }

    // ── 수신 메시지 처리 ──────────────────────────────────
    private fun handleIncomingMessage(publish: Mqtt5Publish) {
        val topic = publish.topic.toString()
        val rawJson = publish.payload
            .map { buf -> StandardCharsets.UTF_8.decode(buf).toString() }
            .orElse("") 

        if (rawJson.isEmpty()) return

        serviceScope.launch {
            try {
                val json = JSONObject(rawJson)
                val pushType = PushType.valueOf(
                    json.optString("type", "NOTIFICATION")
                )
                val message = PushMessage(
                    id = System.currentTimeMillis().toString(),
                    title = json.optString("title", "알림"),
                    body = json.optString("body", ""),
                    type = pushType,
                    topic = topic,
                    receivedAt = System.currentTimeMillis(),
                    data = parseDataMap(json)
                )

                // Repository에 저장
                notificationRepository.save(message)

                // 앱으로 전달
                messageFlow.emit(message)

                // 시스템 알림 표시
                showSystemNotification(message)

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    // ── 시스템 알림 표시 ──────────────────────────────────
    private fun showSystemNotification(message: PushMessage) {
        val channelId = if (message.type == PushType.ALARM) CHANNEL_ID_ALARM
                        else CHANNEL_ID_PUSH

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(message.title)
            .setContentText(message.body)
            .setAutoCancel(true)
            .setPriority(
                if (message.type == PushType.ALARM) NotificationCompat.PRIORITY_MAX
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .apply {
                if (message.type == PushType.ALARM) {
                    setFullScreenIntent(buildAlarmPendingIntent(), true) // 잠금화면 알람
                    setCategory(NotificationCompat.CATEGORY_ALARM)
                    setVibrate(longArrayOf(0, 500, 200, 500, 200, 500))
                }
            }
            .build()

        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(System.currentTimeMillis().toInt(), notification)
    }

    // ── 알림 채널 생성 ────────────────────────────────────
    private fun createNotificationChannels() {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager

        // 서비스 유지 채널
        NotificationChannel(CHANNEL_ID_SERVICE, "MQTT 연결", NotificationManager.IMPORTANCE_MIN)
            .apply { description = "백그라운드 연결 유지" }
            .also { manager.createNotificationChannel(it) }

        // 일반 알림 채널
        NotificationChannel(CHANNEL_ID_PUSH, "Push 알림", NotificationManager.IMPORTANCE_DEFAULT)
            .apply { description = "서버로부터의 알림" }
            .also { manager.createNotificationChannel(it) }

        // 알람 채널 (최우선)
        NotificationChannel(CHANNEL_ID_ALARM, "알람", NotificationManager.IMPORTANCE_HIGH)
            .apply {
                description = "긴급 알람"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 500, 200, 500)
            }.also { manager.createNotificationChannel(it) }
    }

    private fun buildForegroundNotification(status: String) =
        NotificationCompat.Builder(this, CHANNEL_ID_SERVICE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Push 서비스")
            .setContentText(status)
            .setOngoing(true)
            .setSilent(true)
            .build()

    private fun updateForegroundNotification(status: String) {
        val manager = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID_FG, buildForegroundNotification(status))
    }

    private fun buildAlarmPendingIntent(): PendingIntent {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        return PendingIntent.getActivity(this, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun parseDataMap(json: JSONObject): Map<String, String> {
        val data = json.optJSONObject("data") ?: return emptyMap()
        return data.keys().asSequence().associateWith { data.optString(it) }
    }

    private fun disconnect() {
        mqttClient?.disconnect()
        mqttClient = null
    }

    override fun onDestroy() {
        disconnect()
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
