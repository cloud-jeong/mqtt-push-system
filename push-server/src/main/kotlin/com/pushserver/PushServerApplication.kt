package com.pushserver

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.boot.context.properties.EnableConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.ReactiveRedisConnectionFactory
import org.springframework.data.redis.core.ReactiveRedisTemplate
import org.springframework.data.redis.serializer.RedisSerializationContext
import org.springframework.data.redis.serializer.StringRedisSerializer
import org.springframework.kafka.annotation.EnableKafka

@SpringBootApplication
@EnableConfigurationProperties(MqttProperties::class)
class PushServerApplication

fun main(args: Array<String>) {
    runApplication<PushServerApplication>(*args)
}

// ── MQTT 설정 프로퍼티 ────────────────────────────────────
@ConfigurationProperties(prefix = "mqtt")
data class MqttProperties(
    val brokerUrl: String = "tcp://localhost:1883",
    val clientId: String = "push-server",
    val username: String = "",
    val password: String = "",
    val connectionTimeout: Int = 10,
    val keepAliveInterval: Int = 60,
    val cleanSession: Boolean = false
)

// ── Redis 설정 ────────────────────────────────────────────
@Configuration
class RedisConfig {
    @Bean
    fun reactiveRedisTemplate(
        factory: ReactiveRedisConnectionFactory
    ): ReactiveRedisTemplate<String, String> {
        val serializer = StringRedisSerializer()
        val context = RedisSerializationContext
            .newSerializationContext<String, String>(serializer)
            .value(serializer)
            .build()
        return ReactiveRedisTemplate(factory, context)
    }
}

// ── Kafka 설정 ────────────────────────────────────────────
@Configuration
@EnableKafka
class KafkaConfig
