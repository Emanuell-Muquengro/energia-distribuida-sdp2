# Energia Distribuída

[![CI](https://github.com/Emanuell-Muquengro/energia-distribuida-sdp2/actions/workflows/ci.yml/badge.svg)](https://github.com/Emanuell-Muquengro/energia-distribuida-sdp2/actions/workflows/ci.yml)

Simulação de uma comunidade que produz, consome e partilha energia. Casas, escolas e centros de saúde
são **processos independentes** que comunicam por **Apache Kafka**; um Coordinator detecta quem tem
energia a mais e a menos e distribui-a por prioridade.

Projecto individual de Sistemas Distribuídos e Paralelos II, Engenharia Informática, Universidade Católica de Angola (UCAN).

![Visão geral da rede: a Residência A envia 3,2 kWh ao Centro de Saúde e a Central cobre o défice da Escola](docs/img/visao-geral.png)

## O que o sistema faz
- **Distribui energia por prioridade.** Quando não chega para todos, ficam sem energia os consumos menos importantes.
- **Continua a funcionar quando o Coordinator falha.** Um segundo Coordinator assume a liderança em cerca de 7 a 10 segundos.
- **Detecta nós em baixo** em cerca de 6 segundos, por falta de heartbeat, e volta a incluí-los quando recuperam.
- **Desfaz alocações recusadas** com o padrão Saga, em vez de bloquear os serviços.
- **Ignora mensagens duplicadas ou atrasadas** do Kafka.
- **Descobre nós novos sozinho**, sem alterar código nem configuração do frontend.

Há 35 testes automáticos em JUnit, incluindo testes de concorrência e um teste de carga com 2 000 nós.

| Gestão de um nó | Liderança dos Coordinators |
|---|---|
| ![Página de um Consumer Node com os seus dispositivos](docs/img/consumer-node.png) | ![Página dos Coordinators com o líder e a instância em espera](docs/img/coordinators.png) |

## Experimentar
Precisa de Java 21, Maven e Docker.
```bash
mvn clean package -DskipTests
docker compose --profile apps up -d --build
```
Abra http://localhost:4200. Para parar: `docker compose --profile apps down`.

## Documentação
- [Documentação técnica (arquitectura, decisões, concorrência, CAP, falhas, limitações, uso de IA)](docs/ARQUITETURA.md)
- [Contratos Kafka (tópicos, chaves, eventos, payloads, regras)](docs/CONTRATOS-KAFKA.md)
- [Diagramas (arquitectura, implantação, domínio, sequências, estados)](docs/DIAGRAMAS.md)

## Stack
- Java 21, Spring Boot 4.1.2 (Jackson 3, Spring Kafka 4)
- Apache Kafka 4.1 (modo KRaft) + Kafka UI
- Angular 21
- Maven multi-módulo, JUnit, Docker Compose

## Módulos
| Módulo          | Porta | Papel |
|-----------------|-------|-------|
| `contracts`     | —     | Biblioteca partilhada: envelope, tipos de evento, payloads, tópicos, publicação e protecção contra duplicados/atrasados |
| `coordinator`   | 8080  | Recolhe estado, detecta falhas, calcula alocações, elege o líder |
| `consumer-node` | 8081+ | Unidade independente com dispositivos (consumo, produção, armazenamento) |
| `frontend`      | 4200  | Interface Angular (dashboard, nós, Central) |
| `central`       | 8090  | Produção e reserva central simuladas |

## Correr em desenvolvimento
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

Interface Angular (os serviços Spring Boot só expõem a API REST):
```bash
cd frontend && npm install && npx ng serve     # http://localhost:4200
```
Os nós são descobertos automaticamente: cada nó anuncia o seu URL no heartbeat (Kafka), o Coordinator
expõe-no em `/api/network`, e o frontend usa-o. Mais detalhes em [`frontend/`](frontend/README.md).


Para começar com o exemplo do enunciado (frigorífico, TV, painel, bateria): acrescentar `--energia.seed-example=true`.

## Consumer Node — API REST
| Método | Caminho | Descrição |
|--------|---------|-----------|
| GET    | `/api/devices` | Listar dispositivos |
| POST   | `/api/devices` | Adicionar dispositivo |
| PUT    | `/api/devices/{id}` | Configurar dispositivo |
| PATCH  | `/api/devices/{id}/status?value=ACTIVE\|INACTIVE\|UNAVAILABLE` | Activar / desactivar |
| DELETE | `/api/devices/{id}` | Remover |
| GET    | `/api/balance` | Balanço energético actual |
| PUT    | `/api/simulation/hour?value=20` | Fixar hora simulada (perfis de utilização) |
| DELETE | `/api/simulation/hour` | Voltar à hora real |
| POST   | `/api/simulation/advance` | Avançar 1 hora: aplica a carga/descarga às baterias e avança a hora simulada |

## Cálculo do balanço (por intervalo, 1 h por defeito)
1. Consumo (kWh) = potência (kW) × fracção de uso × horas — só dispositivos activos e dentro do horário.
2. Produção (kWh) = produção actual (kW) × horas.
3. Excedente → carrega primeiro as baterias (limite de carga, capacidade); o resto é oferecido à rede.
4. Défice → usa baterias acima da reserva mínima (limite de descarga); o resto é pedido à rede.
5. A energia local é atribuída por prioridade (1 primeiro) → `unmetByPriority` indica o que fica por satisfazer.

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

## Coordinator — alocação
API: `GET /api/network`, `GET /api/rounds/current`, `GET /api/rounds`, `POST /api/rounds` (forçar reavaliação).

Ronda de alocação (corre a cada 3 s **se** algo mudou na rede):
1. Fotografia dos Consumer Nodes **disponíveis**.
2. **Fase 1 — entre nós:** necessidades ordenadas por prioridade (1 primeiro); cada uma é coberta
   pelos fornecedores com mais excedente (algoritmo guloso). Publica `ENERGY_ALLOCATION_PROPOSED`.
3. **Fase 2 — Central:** se sobrar défice, `ENERGY_REQUEST_CREATED` → a Central responde
   `ENERGY_OFFER_CREATED` (limitada pela produção, reserva mínima e limite de fornecimento).
4. **Insuficiência:** o que ficar sem energia são sempre as prioridades mais baixas.
5. Cada alocação precisa de `ENERGY_ALLOCATION_CONFIRMED` do fornecedor **e** do consumidor;
   o fornecedor recusa se o seu excedente actual já não chegar → nova reavaliação.

## Central
`GET /api/central` · `PUT /api/central` (JSON com `capacityKw, currentProductionKw, storageCapacityKwh, storedKwh, minReserveKwh, supplyLimitKw`).

## Guião das demonstrações obrigatórias
| # | Demonstração | Como |
|---|--------------|------|
| 1 | Rede com 2 nós + Coordinator + Central | 4 terminais; interface em :4200 |
| 2 | Adicionar consumo → balanço | Página do nó: adicionar "Ar condicionado" 1,5 kW |
| 3 | Adicionar produção → oferta | Adicionar painel/gerador → excedente aparece no Coordinator |
| 4 | Adicionar bateria → armazenamento | Adicionar bateria → coluna "Bateria" no Coordinator |
| 5 | Remover/desactivar → reavaliação | Desactivar painel → nova ronda no dashboard |
| 6 | Excedentes e défices | Angular, Visão geral: mapa e coluna Balanço |
| 7 | Distribuir entre participantes | Ronda com alocações nó → nó (confirmadas) |
| 8 | Pedir à reserva central | Défice > excedentes → "Pedido à reserva central" |
| 9 | Insuficiência + prioridades | `PUT /api/central` com `supplyLimitKw` baixo → alerta, P mais baixas cortadas |
| 10 | Interromper nó → detecção e recuperação | Ctrl+C num nó → indisponível (~6 s) → reiniciar → recupera |
| + | Failover do Coordinator | 2.º Coordinator: `--energia.coordinator-id=coordinator-2 --server.port=8079`; matar o líder → o standby assume (`scripts/failover-test.sh`) |

## Testes
`mvn clean install` corre todos os testes automáticos:

| Tipo | Classe | O que prova |
|------|--------|-------------|
| Funcional | `BalanceCalculatorTest` | Balanço do exemplo do enunciado (kW vs kWh, baterias, perfis, prioridades) |
| Funcional | `BatteryStepperTest` | Avançar 1 hora: a bateria carrega com excedente, descarrega sem tocar na reserva, várias baterias |
| Funcional | `AllocationEngineTest` | Exemplo da secção 9; prioridades; insuficiência corta prioridades baixas |
| Contrato | `EventCodecTest` | JSON ida-e-volta; campos desconhecidos ignorados (evolução do contrato) |
| Duplicados/atrasos | `EventGuardTest` | Mensagem repetida e mensagem antiga são ignoradas |
| Concorrência | `EventGuardTest`, `ParticipantRegistryConcurrencyTest`, `NetworkStateConcurrencyTest`, `AllocationLedgerConcurrencyTest` | Várias threads ao mesmo tempo: 1 aceitação, 1 detecção, 1 ronda, nunca prometer mais do que o excedente |
| Failover | `LeaderElectionTest` | Eleição pelo menor id, standby, failover, período de escuta |
| Saga (compensação) | `AllocationLedgerSagaTest` | Recusa do fornecedor desfaz a recepção do consumidor; recusa que chega antes da proposta |
| Carga | `AllocationEngineLoadTest` | 2 000 nós alocados em milissegundos, com conservação de energia |

Testes de sistema (com a rede a correr):
```bash
scripts/start-network.sh 3      # arranca Coordinator, Central e 3 nós em segundo plano (logs/)
scripts/failure-test.sh node-b 8082   # kill -9 num nó → mede detecção e recuperação
scripts/failover-test.sh        # 2.º Coordinator em standby; kill -9 no líder → mede o failover
scripts/duplicate-test.sh       # republica uma mensagem real 2x → "ignorado: DUPLICATE"
scripts/load-test.sh 5          # junta 5 nós extra com dispositivos aleatórios
scripts/stop-network.sh
```

## Docker Compose (ambiente reproduzível)
```bash
mvn clean package -DskipTests
docker compose --profile apps up -d --build    # Kafka + Kafka UI + Coordinator + Central + 3 nós
docker stop node-b ; docker start node-b       # falha e recuperação
docker compose --profile apps --profile ha up -d --build   # + coordinator-2 em standby (:8079)
docker stop coordinator                        # failover → coordinator-2 assume
docker compose --profile apps down
```
Sem `--profile apps` sobe só o Kafka (para correr as apps no IntelliJ/terminal).
