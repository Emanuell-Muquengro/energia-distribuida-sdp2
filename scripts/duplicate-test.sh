#!/usr/bin/env bash
# TESTE DE DUPLICADOS: apanha uma mensagem real do Kafka e volta a publicá-la 2 vezes
# (simula o "at-least-once" do Kafka). O Coordinator deve ignorá-las: "ignorado: DUPLICATE".
set -uo pipefail
cd "$(dirname "$0")/.."
TOPIC=energy.node-state
echo "1) À espera da próxima mensagem em $TOPIC (até 15 s)..."
MSG=$(docker exec kafka /opt/kafka/bin/kafka-console-consumer.sh --bootstrap-server localhost:9092 \
      --topic $TOPIC --max-messages 1 --timeout-ms 15000 2>/dev/null)
[ -n "$MSG" ] || { echo "❌ nenhuma mensagem recebida (a rede está a correr?)"; exit 1; }
echo "   apanhada: ${MSG:0:120}..."
echo "2) A republicar a MESMA mensagem 2 vezes"
printf '%s\n%s\n' "$MSG" "$MSG" | docker exec -i kafka /opt/kafka/bin/kafka-console-producer.sh \
      --bootstrap-server localhost:9092 --topic $TOPIC
sleep 3
echo "3) Resultado no Coordinator:"
grep "DUPLICATE" logs/coordinator.log | tail -2 || echo "(se arrancou o Coordinator num terminal, procure lá a linha 'ignorado: DUPLICATE')"
