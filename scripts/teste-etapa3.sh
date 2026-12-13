#!/usr/bin/env bash
# =============================================================================
#  Teste guiado da Etapa 3 — alocação, reserva central, insuficiência, falhas
#
#  Pré-requisitos (cada um no seu terminal, SEM --energia.seed-example):
#    docker compose up -d
#    java -jar coordinator/target/coordinator-1.0.0.jar
#    java -jar central/target/central-1.0.0.jar
#    java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id=node-a --energia.node-name="Residencia A" --server.port=8081
#    java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id=node-b --energia.node-name="Escola" --server.port=8082
#    java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id=node-c --energia.node-name="Centro de Saude" --server.port=8083
#
#  Correr:  bash scripts/teste-etapa3.sh
#  Acompanhar em paralelo: http://localhost:8080 (dashboard do Coordinator)
# =============================================================================
set -u
COORD=http://localhost:8080
CENTRAL=http://localhost:8090
A=http://localhost:8081; B=http://localhost:8082; C=http://localhost:8083

pausa() { echo; read -rp "   ⏎  Enter para continuar..." _; echo; }
titulo() { echo; echo "════════════════════════════════════════════════════════════════"; echo "  $1"; echo "════════════════════════════════════════════════════════════════"; }

# ---------- helpers REST ----------
limpar_no() {   # remove todos os dispositivos de um nó
  for id in $(curl -s "$1/api/devices" | python3 -c 'import sys,json; print(" ".join(str(d["id"]) for d in json.load(sys.stdin)))'); do
    curl -s -X DELETE "$1/api/devices/$id" > /dev/null
  done
}
consumo()  { curl -s -X POST "$1/api/devices" -H 'Content-Type: application/json' \
  -d "{\"name\":\"$2\",\"type\":\"CONSUMPTION\",\"powerKw\":$3,\"priority\":$4}" > /dev/null; }
producao() { curl -s -X POST "$1/api/devices" -H 'Content-Type: application/json' \
  -d "{\"name\":\"$2\",\"type\":\"PRODUCTION\",\"capacityKw\":$3,\"currentProductionKw\":$3}" > /dev/null; }
central()  { curl -s -X PUT "$CENTRAL/api/central" -H 'Content-Type: application/json' \
  -d "{\"capacityKw\":10,\"currentProductionKw\":5,\"storageCapacityKwh\":50,\"storedKwh\":30,\"minReserveKwh\":10,\"supplyLimitKw\":$1}" > /dev/null; }
ronda()    { curl -s -X POST "$COORD/api/rounds" > /dev/null; sleep 3; }

mostrar() {   # resumo da rede + última ronda
  curl -s "$COORD/api/network" | python3 -c '
import sys, json
print("   %-18s %-14s %-13s %9s %9s  %s" % ("PARTICIPANTE","PAPEL","ESTADO","EXCED.","DÉFICE","POR SATISFAZER"))
for n in json.load(sys.stdin):
    unmet = ", ".join("P%d:%s" % (u["priority"], u["kwh"]) for u in n["unmetByPriority"]) or "-"
    print("   %-18s %-14s %-13s %9s %9s  %s" % (n["id"], n["role"], "disponível" if n["available"] else "INDISPONÍVEL",
          n["surplusKwh"], n["deficitKwh"], unmet))'
  echo
  curl -s "$COORD/api/rounds/current" | python3 -c '
import sys, json
r = json.load(sys.stdin)
print("   Ronda %s  (%s)  estado=%s" % (r["roundId"], r["reason"], r["status"]))
for a in r["allocations"]:
    print("     %-8s → %-8s %6s kWh  P%d  %s" % (a["providerId"], a["consumerId"], a["kwh"], a["priority"], a["status"]))
if r["centralRequestedKwh"]:
    print("   Central: pedido %s kWh, oferta %s kWh" % (r["centralRequestedKwh"], r["centralOfferedKwh"]))
if r["unmet"]:
    print("   ⚠️  INSUFICIÊNCIA: " + ", ".join("%s P%d: %s kWh" % (u["nodeId"], u["priority"], u["kwh"]) for u in r["unmet"]))
else:
    print("   ✅ " + (r["note"] or "sem défices"))'
}

# =============================================================================
titulo "0. Preparação: limpar os nós e repor a Central"
limpar_no $A; limpar_no $B; limpar_no $C
central 8
sleep 4
mostrar
echo "   ESPERADO: 3 nós + central disponíveis, tudo a zero."
pausa

titulo "1. Montar o cenário (exemplo inspirado na secção 9 do enunciado)"
echo "   Residência A: painel 8 kW | frigorífico 0,5 (P1) + iluminação 2,5 (P2)   → +5 kWh"
echo "   Escola:       painel 2 kW | computadores 3 (P2) + ar condicionado 2 (P3) → −3 kWh"
echo "   Centro Saúde: gerador 1 kW| equip. médico 3 (P1) + iluminação 1 (P2)    → −3 kWh"
producao $A "Painel solar" 8;  consumo $A "Frigorifico" 0.5 1;   consumo $A "Iluminacao" 2.5 2
producao $B "Painel solar" 2;  consumo $B "Computadores" 3 2;    consumo $B "Ar condicionado" 2 3
producao $C "Gerador" 1;       consumo $C "Equipamento medico" 3 1; consumo $C "Iluminacao" 1 2
sleep 6
mostrar
cat <<'TXT'

   ESPERADO (demonstrações 2, 3, 6, 7, 8):
     node-a excedente 5 | node-b défice 3 (P2:1, P3:2) | node-c défice 3 (P1:2, P2:1)
     Alocações por PRIORIDADE:  node-a → node-c 2 (P1) ; node-a → node-b 1 (P2) ;
                                node-a → node-c 1 (P2) ; node-a → node-b 1 (P3)
     Sobra 1 kWh (node-b P3) → pedido à Central → central → node-b 1 (P3)
     Todas "CONFIRMED" e sem insuficiência.
TXT
pausa

titulo "2. Insuficiência energética: Central limitada a 0,5 kW"
central 0.5
ronda
mostrar
echo
echo "   ESPERADO (demonstração 9): Central oferece só 0,5 kWh → INSUFICIÊNCIA node-b P3: 0,5 kWh"
echo "   (a prioridade MAIS BAIXA da rede é a única que fica sem energia)"
pausa

titulo "3. Central sem capacidade (limite 0)"
central 0
ronda
mostrar
echo
echo "   ESPERADO: INSUFICIÊNCIA node-b P3: 1 kWh — P1 e P2 continuam todas servidas pelo node-a"
pausa

titulo "4. Desactivar um dispositivo → reavaliação automática"
central 8
ID=$(curl -s $B/api/devices | python3 -c 'import sys,json; print([d["id"] for d in json.load(sys.stdin) if d["name"]=="Ar condicionado"][0])')
curl -s -X PATCH "$B/api/devices/$ID/status?value=INACTIVE" > /dev/null
sleep 6
mostrar
echo
echo "   ESPERADO (demonstração 5): node-b passa a défice 1 (só P2) → nova ronda SEM pedido à central"
echo "   (total défice 4 ≤ excedente 5). Reponha:"
curl -s -X PATCH "$B/api/devices/$ID/status?value=ACTIVE" > /dev/null
pausa

titulo "5. Falha de um fornecedor"
echo "   👉 Agora faça Ctrl+C no terminal do node-a (Residência A) e espere ~10 s."
pausa
mostrar
echo
echo "   ESPERADO (demonstração 10): node-a INDISPONÍVEL; nova ronda com TODO o défice (6 kWh)"
echo "   pedido à Central (limite 8) → alocações central → node-c / node-b, sem insuficiência."
pausa

titulo "6. Recuperação"
echo "   👉 Volte a arrancar o node-a (mesmo comando). Os dispositivos estão na BD dele (data/node-a.mv.db)."
echo "      Espere ~15 s (arranque + heartbeat + refresh do estado)."
pausa
mostrar
echo
echo "   ESPERADO: node-a disponível de novo, excedente 5 → as alocações voltam a vir do node-a."
echo
echo "   ✔ Fim do teste. Logs úteis: terminal do Coordinator (🔄 Ronda, ➜, 🏭, ⚠️ INSUFICIÊNCIA)."
