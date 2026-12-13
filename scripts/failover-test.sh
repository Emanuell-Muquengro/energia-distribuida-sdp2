#!/usr/bin/env bash
# TESTE DE FAILOVER DO COORDINATOR (activo-passivo):
#  1. arranca um 2.º Coordinator (coordinator-2, porta 8079) em standby
#  2. mata o líder (coordinator-1) com kill -9
#  3. mede quanto tempo o coordinator-2 demora a assumir a liderança
#  4. reinicia o coordinator-1 (failback: o menor id volta a ser líder)
# Pré-requisito: rede arrancada com scripts/start-network.sh
set -uo pipefail
cd "$(dirname "$0")/.."

leader_of() {   # leader_of <porta> → true/false
  curl -s "localhost:$1/api/leader" | python3 -c "import json,sys; print(str(json.load(sys.stdin)['leader']).lower())" 2>/dev/null
}
wait_leader() { # wait_leader <porta> <true|false> <timeout>
  local start=$(date +%s)
  while [ $(( $(date +%s) - start )) -lt "$3" ]; do
    [ "$(leader_of "$1")" = "$2" ] && { echo $(( $(date +%s) - start )); return 0; }
    sleep 0.5
  done
  return 1
}

echo "1) coordinator-1 (8080) é líder? $(leader_of 8080)"
if [ ! -f logs/coordinator-2.pid ] || ! kill -0 "$(cat logs/coordinator-2.pid)" 2>/dev/null; then
  echo "2) A arrancar coordinator-2 na porta 8079 (standby)..."
  nohup java -jar coordinator/target/coordinator-1.0.0.jar --energia.coordinator-id=coordinator-2 --server.port=8079 \
        > logs/coordinator-2.log 2>&1 &
  echo $! > logs/coordinator-2.pid
  until curl -s localhost:8079/actuator/health | grep -q UP; do sleep 1; done
  sleep 8   # período de escuta + heartbeats
fi
echo "   coordinator-2 é líder? $(leader_of 8079)  (esperado: false → standby)"

echo "3) kill -9 no LÍDER coordinator-1"
kill -9 "$(cat logs/coordinator.pid)"
if t=$(wait_leader 8079 true 30); then
  echo "   ✅ FAILOVER: coordinator-2 assumiu a liderança em ~${t}s"
else
  echo "   ❌ coordinator-2 não assumiu em 30s"; exit 1
fi
sleep 4
curl -s localhost:8079/api/rounds/current | python3 -c "
import json,sys; r=json.load(sys.stdin); print(f\"   Ronda pelo novo líder: {r['roundId']} — motivo: {r['reason']}\")" 2>/dev/null

echo "4) A reiniciar coordinator-1 (failback)"
nohup java -jar coordinator/target/coordinator-1.0.0.jar > logs/coordinator.log 2>&1 &
echo $! > logs/coordinator.pid
if t=$(wait_leader 8080 true 60); then echo "   ✅ coordinator-1 voltou a ser líder em ~${t}s; coordinator-2 em standby: $(leader_of 8079 | sed 's/false/sim/;s/true/NÃO/')"
else echo "   ❌ coordinator-1 não retomou a liderança"; fi
echo "Dashboards: http://localhost:8080 e http://localhost:8079"
