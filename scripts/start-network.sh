#!/usr/bin/env bash
# Arranca a rede completa em segundo plano (logs em logs/).
# Uso: scripts/start-network.sh [número de consumer nodes, por defeito 3]
set -euo pipefail
cd "$(dirname "$0")/.."
N=${1:-3}
mkdir -p logs

start() {   # start <nome> <jar> [args...]
  local name=$1; shift
  local jar=$1; shift
  nohup java -jar "$jar" "$@" > "logs/$name.log" 2>&1 &
  echo $! > "logs/$name.pid"
  echo "▶ $name (pid $!)"
}

start coordinator coordinator/target/coordinator-1.0.0.jar
start central central/target/central-1.0.0.jar
NAMES=("Residencia A" "Residencia B" "Centro de Saude" "Escola" "Empresa" "Loja" "Hospital" "Fabrica" "Mercado")
for i in $(seq 1 "$N"); do
  id="node-$(printf "\\x$(printf %x $((96 + i)))")"          # node-a, node-b, ...
  name=${NAMES[$((i - 1)) % ${#NAMES[@]}]}
  extra=""
  [ "$i" -eq 1 ] && extra="--energia.seed-example=true"
  start "$id" consumer-node/target/consumer-node-1.0.0.jar \
        --energia.node-id="$id" --energia.node-name="$name" --server.port=$((8080 + i)) $extra
done
echo "Interface: http://localhost:4200 (cd frontend && npx ng serve; aguarde ~15 s pelo arranque)"
