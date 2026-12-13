#!/usr/bin/env bash
# Pára todos os processos arrancados por start-network.sh
cd "$(dirname "$0")/.."
for f in logs/*.pid; do
  [ -e "$f" ] || continue
  kill "$(cat "$f")" 2>/dev/null && echo "■ $(basename "$f" .pid) parado"
  rm -f "$f"
done
