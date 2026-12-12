# Energia Distribuída — SDP II (UCAN)

Plataforma distribuída de gestão e partilha de energia: Consumer Nodes, Coordinator e
Production & Reserve Central, como **processos independentes** que comunicam por **Apache Kafka**.

## Stack
- Java 21, Spring Boot 4.1.2 (Jackson 3, Spring Kafka 4)
- Apache Kafka 4.1 (modo KRaft) + Kafka UI
- Maven multi-módulo

## Módulos
| Módulo          | Porta | Papel |
|-----------------|-------|-------|
| `contracts`     | —     | Biblioteca partilhada: envelope, tipos de evento, payloads, tópicos, publicação e protecção contra duplicados/atrasados |
| `coordinator`   | 8080  | Recolhe estado, detecta falhas, (etapa 3) calcula alocações |
| `consumer-node` | 8081+ | Unidade independente com dispositivos (consumo, produção, armazenamento) |
| `central`       | 8090  | Produção e reserva central simuladas |

## Como correr (etapa 1)
```bash
# 1. Infraestrutura
docker compose up -d                 # Kafka em localhost:9092, Kafka UI em http://localhost:8085

# 2. Compilar tudo
mvn clean install -DskipTests

# 3. Cada componente num terminal diferente (processos independentes)
java -jar coordinator/target/coordinator-1.0.0.jar
java -jar central/target/central-1.0.0.jar
java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id=node-a --energia.node-name="Residencia A" --server.port=8081
java -jar consumer-node/target/consumer-node-1.0.0.jar --energia.node-id=node-b --energia.node-name="Escola" --server.port=8082
```
Ver participantes: `curl http://localhost:8080/api/participants`

Teste de falha: fechar (Ctrl+C) o node-b → após ~6 s o Coordinator regista `INDISPONÍVEL`;
voltar a arrancá-lo → regista `RECUPEROU`.

## Tópicos Kafka
| Tópico               | Eventos | Chave |
|----------------------|---------|-------|
| `energy.node-state`  | PRODUCTION/CONSUMPTION/STORAGE_UPDATED, SURPLUS/DEFICIT_DETECTED | id do emissor |
| `energy.market`      | REQUEST_CREATED, OFFER_CREATED | id do emissor |
| `energy.allocations` | ALLOCATION_PROPOSED, ALLOCATION_CONFIRMED | id do emissor |
| `energy.node-status` | NODE_HEARTBEAT, ENERGY_NODE_UNAVAILABLE, ENERGY_NODE_RECOVERED | id do emissor |

## Regras de processamento
- **Formato:** JSON com envelope comum (`eventId`, `type`, `sourceId`, `sourceRole`, `sequence`, `occurredAt`, `correlationId`, `payload`).
- **Ordem:** a chave de partição é o `sourceId` → eventos do mesmo emissor no mesmo tópico chegam por ordem.
- **Duplicados:** `eventId` já processado → ignorado (`EventGuard`).
- **Atrasados / fora de ordem:** `sequence` ≤ última processada para (emissor, tipo) → ignorado.
- **Sequência após reinício:** começa no instante de arranque, por isso continua sempre a crescer.
- **Unidades:** potência em **kW**, energia em **kWh**. Prioridade 1 = mais importante.
