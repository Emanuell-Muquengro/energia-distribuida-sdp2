#!/usr/bin/env bash
# TESTE DE FALHA: mata um nó abruptamente (kill -9, como uma falha de energia real)
# e mede quanto tempo o Coordinator demora a detectar e a recuperar.
# Uso (com a rede arrancada por start-network.sh): scripts/failure-test.sh [node-id] [porta]
set -uo pipefail
cd "$(dirname "$0")/.."
NODE=${1:-node-b}
PORT=${2:-8082}

available() {   # devolve true/false conforme o Coordinator
  curl -s localhost:8080/api/network | python3 -c "
import json,sys
nodes=json.load(sys.stdin)
print(next((str(n['available']).lower() for n in nodes if n['id']=='$NODE'), 'missing'))"
}

wait_for() {    # wait_for <estado esperado> <timeout s>
  local start=$(date +%s)
  while [ $(( $(date +%s) - start )) -lt "$2" ]; do
    [ "$(available)" = "$1" ] && { echo $(( $(date +%s) - start )); return 0; }
    sleep 0.5
  done
  return 1
}

echo "1) Estado inicial de $NODE: $(available)"
[ "$(available)" = "true" ] || { echo "❌ $NODE não está disponível — arranque a rede primeiro"; exit 1; }

PID=$(cat "logs/$NODE.pid")
echo "2) kill -9 $PID ($NODE) — falha abrupta, sem desligar com calma"
kill -9 "$PID"

if t=$(wait_for false 20); then echo "   ✅ Coordinator detectou a falha em ~${t}s"; else echo "   ❌ falha NÃO detectada em 20s"; exit 1; fi

echo "3) A reiniciar $NODE (os dispositivos continuam na BD do nó)"
nohup java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id="$NODE" --server.port="$PORT" \
      > "logs/$NODE.log" 2>&1 &
echo $! > "logs/$NODE.pid"

if t=$(wait_for true 60); then echo "   ✅ $NODE recuperado ${t}s após reinício"; else echo "   ❌ $NODE não recuperou em 60s"; exit 1; fi
echo "Ver no log do Coordinator: grep -E 'INDISPON|RECUPEROU' logs/coordinator.log"
