#!/usr/bin/env bash
# TESTE DE FAILOVER DO COORDINATOR (activo-passivo):
#  1. espera que o coordinator-1 (8080) seja líder
#  2. arranca um 2.º Coordinator (coordinator-2, porta 8079) e confirma que fica em STANDBY
#  3. mata o líder (kill -9) e mede quanto tempo o coordinator-2 demora a assumir
#  4. reinicia o coordinator-1 (failback) e confirma que há sempre UM só líder
# Pré-requisito: rede arrancada com scripts/start-network.sh
set -uo pipefail
cd "$(dirname "$0")/.."

leader_of() {   # leader_of <porta> → true / false / (vazio se não responder)
  curl -s --max-time 2 "localhost:$1/api/leader" | python3 -c "import json,sys; print(str(json.load(sys.stdin)['leader']).lower())" 2>/dev/null
}
wait_state() {  # wait_state <porta> <true|false> <timeout s> → imprime segundos que demorou
  local start=$(date +%s)
  while [ $(( $(date +%s) - start )) -lt "$3" ]; do
    [ "$(leader_of "$1")" = "$2" ] && { echo $(( $(date +%s) - start )); return 0; }
    sleep 0.5
  done
  return 1
}

echo "1) À espera que o coordinator-1 (8080) seja líder (até 90 s)..."
wait_state 8080 true 90 > /dev/null || { echo "   ❌ coordinator-1 não ficou líder — a rede está a correr?"; exit 1; }
echo "   ✅ coordinator-1 é LÍDER"

if [ ! -f logs/coordinator-2.pid ] || ! kill -0 "$(cat logs/coordinator-2.pid)" 2>/dev/null; then
  echo "2) A arrancar coordinator-2 na porta 8079..."
  nohup java -jar coordinator/target/coordinator-1.0.0.jar --energia.coordinator-id=coordinator-2 --server.port=8079 \
        > logs/coordinator-2.log 2>&1 &
  echo $! > logs/coordinator-2.pid
  until curl -s --max-time 2 localhost:8079/actuator/health | grep -q UP; do sleep 1; done
fi
sleep 10   # período de escuta (6 s) + margem
s2=$(leader_of 8079); s1=$(leader_of 8080)
echo "   coordinator-1 líder? $s1 | coordinator-2 líder? $s2"
if [ "$s1" = "true" ] && [ "$s2" = "false" ]; then echo "   ✅ um só líder; coordinator-2 em STANDBY"
else echo "   ❌ estado inesperado (esperado: 1=true, 2=false)"; exit 1; fi

echo "3) kill -9 no LÍDER coordinator-1"
kill -9 "$(cat logs/coordinator.pid)"
if t=$(wait_state 8079 true 30); then
  echo "   ✅ FAILOVER: coordinator-2 assumiu a liderança em ~${t}s (detecção 6 s + avaliação)"
else
  echo "   ❌ coordinator-2 não assumiu em 30 s"; exit 1
fi
sleep 4
curl -s localhost:8079/api/rounds/current | python3 -c "
import json,sys; r=json.load(sys.stdin); print(f\"   Ronda feita pelo novo líder: {r['roundId']} — motivo: {r['reason']}\")" 2>/dev/null

echo "4) A reiniciar coordinator-1 (failback)"
nohup java -jar coordinator/target/coordinator-1.0.0.jar > logs/coordinator.log 2>&1 &
echo $! > logs/coordinator.pid
if t=$(wait_state 8079 false 90); then echo "   ✅ coordinator-2 voltou a STANDBY ~${t}s após o reinício (viu o coordinator-1)"
else echo "   ❌ coordinator-2 não largou a liderança"; exit 1; fi
if wait_state 8080 true 30 > /dev/null; then echo "   ✅ coordinator-1 é de novo LÍDER"; fi
echo "   Estado final: coordinator-1=$(leader_of 8080), coordinator-2=$(leader_of 8079)  (esperado: true, false)"
echo "Acompanhar no Angular: http://localhost:4200/coordinators"
