#!/bin/bash
# ============================================================
# mqtt-push-system 전체 배포 스크립트
# ============================================================
set -e

echo "======================================"
echo " MQTT Push System - K8s 배포"
echo "======================================"

# 1. Strimzi Kafka Operator 설치
echo "[1/6] Strimzi Operator 설치..."
kubectl create namespace kafka --dry-run=client -o yaml | kubectl apply -f -
kubectl create -f https://strimzi.io/install/latest?namespace=kafka 2>/dev/null || true
echo "Strimzi Operator 준비 대기 중..."
kubectl wait --for=condition=ready pod -l name=strimzi-cluster-operator -n kafka --timeout=120s

# 2. Kafka 클러스터 배포
echo "[2/6] Kafka 클러스터 배포..."
kubectl apply -f k8s/kafka/01-kafka-cluster.yaml
echo "Kafka 준비 대기 중 (최대 5분)..."
kubectl wait kafka/push-kafka --for=condition=Ready --timeout=300s -n kafka

# 3. EMQX Operator + 클러스터 배포
echo "[3/6] EMQX 배포..."
kubectl create namespace emqx --dry-run=client -o yaml | kubectl apply -f -
helm repo add emqx https://repos.emqx.io/charts 2>/dev/null || true
helm repo update
helm upgrade --install emqx-operator emqx/emqx-operator \
    --namespace emqx --create-namespace \
    --wait --timeout 120s
kubectl apply -f k8s/emqx/01-emqx-cluster.yaml
echo "EMQX 준비 대기 중..."
sleep 30

# 4. Push Server 이미지 빌드
echo "[4/6] Push Server 빌드..."
cd push-server
./gradlew jibDockerBuild
cd ..

# 5. Push Server 배포
echo "[5/6] Push Server 배포..."
kubectl apply -f k8s/push-server/01-push-server.yaml
kubectl wait --for=condition=ready pod -l app=push-server -n push-server --timeout=120s

# 6. 상태 확인
echo "[6/6] 배포 상태 확인..."
echo ""
echo "=== Kafka ==="
kubectl get kafka -n kafka
echo ""
echo "=== EMQX ==="
kubectl get emqx -n emqx
echo ""
echo "=== Push Server ==="
kubectl get pods -n push-server

echo ""
echo "======================================"
echo " 배포 완료!"
echo ""
echo " API:      http://push-api.k8s.local/swagger-ui.html"
echo " EMQX UI:  kubectl port-forward svc/emqx-dashboard 18083:18083 -n emqx"
echo " Kafka UI: kubectl port-forward svc/push-kafka-kafka-bootstrap 9092:9092 -n kafka"
echo "======================================"
