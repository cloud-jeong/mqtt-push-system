# MQTT Push System

Wi-Fi 환경 안드로이드 단말 대상 대규모 Push 서비스

## 아키텍처

```
[Android 단말] ──Wi-Fi──▶ [EMQX MQTT Broker (K8s)]
                                    ▲
                                    │ MQTT publish
                          [Push Server (Spring Boot)]
                                    ▲
                                    │ consume
                              [Kafka Cluster]
                                    ▲
                                    │ produce
                            [REST API /api/v1/push]
```

## 구성 요소

### K8s 인프라
| 컴포넌트 | 기술 | 역할 |
|---------|------|------|
| Kafka | Strimzi 3.7 (3 replica) | 메시지 큐, 비동기 처리 |
| EMQX | EMQX 5.6 (3 replica) | MQTT 브로커, 단말 연결 관리 |
| Redis | Redis 7.2 | 디바이스 세션/그룹 관리 |
| Push Server | Spring Boot 3.2 (3 replica) | REST API + Kafka Consumer |

### Kafka Topics
| 토픽 | 파티션 | 용도 |
|------|--------|------|
| push-unicast | 12 | 1:1 + 멀티캐스트 |
| push-broadcast | 6 | 전체 브로드캐스트 |
| push-group | 12 | 그룹 push |

### MQTT Topic 구조
```
push/device/{deviceId}   ← 단말별 알림 (QoS 1)
push/alarm/{deviceId}    ← 단말별 알람 (QoS 2, 정확히 1회)
push/broadcast           ← 전체 브로드캐스트 (QoS 1)
push/group/{groupId}     ← 그룹 push (QoS 1)
```

### Android 앱
- **언어**: Kotlin
- **UI**: Jetpack Compose + Material3
- **DI**: Hilt
- **MQTT**: HiveMQ Client 1.3.3
- **백그라운드**: Foreground Service (앱 종료 후에도 연결 유지)
- **자동 재시작**: BootReceiver (기기 재부팅 후 자동 연결)

## 빠른 시작

### 1. K8s 전체 배포
```bash
chmod +x deploy.sh
./deploy.sh
```

### 2. Push 테스트 (curl)
```bash
# 단건 알람 전송
curl -X POST http://push-api.k8s.local/api/v1/push/alarm/{deviceId} \
  -H "Content-Type: application/json" \
  -d '{
    "title": "긴급 알람",
    "body": "즉시 확인하세요",
    "type": "ALARM",
    "priority": "HIGH"
  }'

# 전체 브로드캐스트
curl -X POST http://push-api.k8s.local/api/v1/push/broadcast \
  -H "Content-Type: application/json" \
  -d '{
    "payload": {
      "title": "공지사항",
      "body": "전체 공지입니다",
      "type": "NOTIFICATION"
    }
  }'
```

### 3. Android 앱 빌드
```bash
cd android-app
./gradlew assembleDebug
# app/build/outputs/apk/debug/app-debug.apk
```

## 규모별 확장 가이드

| 단말 수 | EMQX | Kafka | Push Server |
|--------|------|-------|-------------|
| ~1,000 | 1 replica | 1 broker | 1 replica |
| ~10,000 | 3 replica | 3 broker | 2 replica |
| ~100,000 | 5+ replica | 5+ broker | 3+ replica |

## 모니터링
```bash
# EMQX 대시보드 (admin/public)
kubectl port-forward svc/emqx-dashboard 18083:18083 -n emqx
# → http://localhost:18083

# Push Server 메트릭 (Prometheus)
http://push-api.k8s.local/actuator/prometheus

# Kafka 토픽 현황
kubectl exec -it push-kafka-kafka-0 -n kafka -- \
  bin/kafka-topics.sh --bootstrap-server localhost:9092 --list
```
