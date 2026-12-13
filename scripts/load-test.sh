#!/usr/bin/env bash
# TESTE DE CARGA / ESCALABILIDADE: junta K nós extra à rede em execução, cada um com
# dispositivos aleatórios, e verifica que o Coordinator os integra e aloca energia.
# Uso: scripts/load-test.sh [K, por defeito 5]   (cada nó usa ~250 MB de RAM)
set -uo pipefail
cd "$(dirname "$0")/.."
K=${1:-5}
for i in $(seq 1 "$K"); do
  id="load-$i"; port=$((8100 + i))
  nohup java -Xmx256m -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id="$id" \
        --energia.node-name="Carga $i" --server.port=$port > "logs/$id.log" 2>&1 &
  echo $! > "logs/$id.pid"
done
echo "▶ $K nós extra a arrancar..."
for i in $(seq 1 "$K"); do
  port=$((8100 + i))
  until curl -s "localhost:$port/actuator/health" | grep -q UP; do sleep 1; done
  if (( i % 2 )); then   # ímpares: produtores (excedente)
    body='{"name":"Painel","type":"PRODUCTION","capacityKw":'$((2 + RANDOM % 6))',"currentProductionKw":'$((2 + RANDOM % 4))'}'
  else                   # pares: consumidores (défice) com prioridade aleatória
    body='{"name":"Carga","type":"CONSUMPTION","powerKw":'$((1 + RANDOM % 5))',"priority":'$((1 + RANDOM % 5))'}'
  fi
  curl -s -o /dev/null -X POST "localhost:$port/api/devices" -H 'Content-Type: application/json' -d "$body"
  echo "   load-$i pronto"
done
sleep 8
curl -s localhost:8080/api/rounds/current | python3 -c "
import json,sys
r=json.load(sys.stdin)
print(f\"Ronda {r['roundId']}: excedente {r['totalSurplusKwh']} kWh, défice {r['totalDeficitKwh']} kWh, \"
      f\"{len(r['allocations'])} alocações, por satisfazer {r['unmetKwh']} kWh\")"
curl -s localhost:8080/api/network | python3 -c "
import json,sys; n=json.load(sys.stdin); print(f'Participantes disponíveis: {sum(x[\"available\"] for x in n)}/{len(n)}')"
echo "Para parar só os nós de carga: for f in logs/load-*.pid; do kill \$(cat \$f); rm \$f; done"
