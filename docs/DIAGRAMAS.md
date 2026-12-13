# Diagramas

Os diagramas usam [Mermaid](https://mermaid.js.org) e são desenhados automaticamente pelo GitHub
(e pelo IntelliJ com o plugin Mermaid).

---

## 1. Arquitectura (componentes e comunicação)

```mermaid
flowchart LR
    subgraph Nos["Consumer Nodes (N instâncias do mesmo JAR)"]
        A["node-a<br/>REST + página<br/>H2 própria"]
        B["node-b<br/>REST + página<br/>H2 própria"]
        C["node-c ..."]
    end

    K[("Apache Kafka<br/>energy.node-state<br/>energy.market<br/>energy.allocations<br/>energy.node-status")]

    CO["Coordinator (líder)<br/>estado da rede<br/>motor de alocação<br/>detecção de falhas<br/>dashboard"]
    CO2["Coordinator (standby)<br/>mesmo estado<br/>assume se o líder falhar"]
    CE["Production & Reserve Central<br/>produção e reserva simuladas"]

    U(("Utilizador")) --> FE["Frontend Angular<br/>:4200"]
    FE -->|REST| A
    FE -->|REST| B
    FE -->|REST /api/network, /api/leader| CO
    FE -->|REST /api/central| CE

    A <-->|eventos| K
    B <-->|eventos| K
    C <-->|eventos| K
    CO <-->|eventos| K
    CO2 <-.->|eventos| K
    CE <-->|eventos| K
```

Nenhum serviço chama outro directamente: **toda** a comunicação entre componentes passa pelo Kafka.
O HTTP é usado apenas entre o utilizador e cada serviço.

---

## 2. Implantação (Docker Compose)

```mermaid
flowchart TB
    subgraph Host["Computador (Docker)"]
        subgraph Net["Rede Docker"]
            KF["kafka<br/>apache/kafka:4.1.0<br/>:29092 interno"]
            UI["kafka-ui<br/>:8085"]
            CO["coordinator<br/>:8080"]
            CE["central<br/>:8090"]
            NA["node-a<br/>:8081"]
            NB["node-b<br/>:8082"]
            NC["node-c<br/>:8083"]
        end
        VA[("volume node-a-data")]
        VB[("volume node-b-data")]
        VC[("volume node-c-data")]
    end
    UI --> KF
    CO --> KF
    CE --> KF
    NA --> KF
    NB --> KF
    NC --> KF
    NA --- VA
    NB --- VB
    NC --- VC
```

- Profile Spring `docker` → `spring.kafka.bootstrap-servers=kafka:29092`.
- Cada nó tem um **volume próprio** com a sua base H2 (*database per service*).
- O Kafka expõe também `localhost:9092` para correr as aplicações fora do Docker (IntelliJ).

---

## 3. Modelo de domínio

```mermaid
classDiagram
    direction LR

    class Device {
        Long id
        String name
        DeviceType type
        DeviceStatus status
        Double powerKw
        Integer priority
        Integer startHour
        Integer endHour
        Double dutyCycle
        Double capacityKw
        Double currentProductionKw
        Double capacityKwh
        Double storedKwh
        Double minReserveKwh
        Double maxChargeKw
        Double maxDischargeKw
        consumesAt(hour) boolean
    }
    class DeviceType {
        <<enumeration>>
        CONSUMPTION
        PRODUCTION
        STORAGE
    }
    class DeviceStatus {
        <<enumeration>>
        ACTIVE
        INACTIVE
        UNAVAILABLE
    }
    class EnergyBalance {
        double producedKwh
        double consumedKwh
        double chargeKwh
        double dischargeKwh
        double surplusKwh
        double deficitKwh
        List~PriorityDemand~ unmetByPriority
        Status status
    }
    class PriorityDemand {
        int priority
        double kwh
    }
    class NodeEnergyState {
        String id
        ParticipantRole role
        double surplusKwh
        double deficitKwh
        List~PriorityDemand~ unmetByPriority
    }
    class AllocationRound {
        String roundId
        Status status
        double centralRequestedKwh
        Double centralOfferedKwh
        List~Demand~ unmet
    }
    class AllocationEntry {
        String allocationId
        Boolean providerAccepted
        Boolean consumerAccepted
        status() Status
    }
    class PlannedAllocation {
        String providerId
        String consumerId
        double kwh
        int priority
    }
    class Demand {
        String nodeId
        int priority
        double kwh
    }

    Device --> DeviceType
    Device --> DeviceStatus
    EnergyBalance "1" o-- "*" PriorityDemand
    NodeEnergyState "1" o-- "*" PriorityDemand
    AllocationRound "1" *-- "*" AllocationEntry
    AllocationEntry --> PlannedAllocation
    AllocationRound "1" o-- "*" Demand : unmet
```

`Device` e `EnergyBalance` vivem no **Consumer Node**; `NodeEnergyState`, `AllocationRound`,
`AllocationEntry` e `Demand` vivem no **Coordinator**. `PriorityDemand` é partilhado pelo contrato.

---

## 4. Sequência — alteração de um dispositivo até à partilha de energia

```mermaid
sequenceDiagram
    autonumber
    actor U as Utilizador
    participant NB as node-b
    participant K as Kafka
    participant CO as Coordinator
    participant NA as node-a

    U->>NB: POST /api/devices (Ar condicionado 3 kW, P3)
    NB->>NB: grava na H2 (transacção)
    Note over NB: AFTER_COMMIT → recalcula balanço
    NB->>K: ENERGY_CONSUMPTION_UPDATED
    NB->>K: ENERGY_DEFICIT_DETECTED (3 kWh, P3)
    K->>CO: eventos (energy.node-state)
    CO->>CO: EventGuard (duplicado? atrasado?)
    CO->>CO: NetworkState actualizado → dirty
    Note over CO: ronda (≤ 3 s): AllocationEngine
    CO->>K: ALLOCATION_PROPOSED (node-a → node-b, 3 kWh)
    K->>NA: proposta
    K->>NB: proposta
    NA->>NA: excedente chega? reserva 3 kWh
    NA->>K: ALLOCATION_CONFIRMED (accepted=true)
    NB->>NB: regista recepção
    NB->>K: ALLOCATION_CONFIRMED (accepted=true)
    K->>CO: confirmações
    CO->>CO: alocação CONFIRMED
```

---

## 5. Sequência — pedido à reserva central e insuficiência

```mermaid
sequenceDiagram
    autonumber
    participant CO as Coordinator
    participant K as Kafka
    participant CE as Central
    participant NC as node-c

    CO->>CO: fase 1 (entre nós): sobram 2,3 kWh por cobrir
    CO->>K: ENERGY_REQUEST_CREATED (2,3 kWh, correlationId = ronda)
    Note over CO: ronda fica WAITING_CENTRAL (timeout 5 s)
    K->>CE: pedido
    CE->>CE: disponível = min(limite, produção + armazenado − reserva)
    CE->>K: ENERGY_OFFER_CREATED (1 kWh, inReplyTo = pedido)
    K->>CO: oferta
    CO->>CO: distribui 1 kWh por prioridade (P1 primeiro)
    CO->>K: ALLOCATION_PROPOSED (central → node-b, P3)
    alt ainda falta energia
        CO->>CO: INSUFICIÊNCIA: node-c P4 sem energia
        Note over CO,NC: as prioridades mais baixas são cortadas primeiro
    end
```

---

## 6. Sequência — falha e recuperação de um nó

```mermaid
sequenceDiagram
    autonumber
    participant NA as node-a
    participant K as Kafka
    participant CO as Coordinator

    loop a cada 2 s
        NA->>K: NODE_HEARTBEAT
        K->>CO: heartbeat → lastSeen = agora
    end
    Note over NA: falha (kill -9 / Ctrl+C / rede)
    loop FailureDetector a cada 1 s
        CO->>CO: lastSeen há mais de 6 s?
    end
    CO->>K: ENERGY_NODE_UNAVAILABLE (node-a)
    CO->>CO: rede dirty → nova ronda SEM node-a
    Note over NA: reinício (dispositivos continuam na H2)
    NA->>K: NODE_HEARTBEAT
    K->>CO: heartbeat de nó indisponível
    CO->>K: ENERGY_NODE_RECOVERED (node-a)
    NA->>K: estado (refresh periódico)
    CO->>CO: nova ronda COM node-a
```

---

## 7. Sequência — Saga: compensação quando o fornecedor recusa

```mermaid
sequenceDiagram
    autonumber
    participant CO as Coordinator
    participant K as Kafka
    participant NA as node-a (fornecedor)
    participant NB as node-b (consumidor)

    CO->>K: ALLOCATION_PROPOSED (node-a → node-b, 3 kWh)
    K->>NB: proposta
    NB->>NB: regista "vou receber 3 kWh"
    NB->>K: CONFIRMED (node-b, accepted=true)
    K->>NA: proposta
    NA->>NA: excedente mudou: só 1 kWh
    NA->>K: CONFIRMED (node-a, accepted=false)
    K->>NB: recusa do fornecedor
    NB->>NB: COMPENSAÇÃO: desfaz a recepção dos 3 kWh
    K->>CO: recusa
    CO->>CO: alocação REJECTED → nova ronda
```

---

## 8. Sequência — failover do Coordinator

```mermaid
sequenceDiagram
    autonumber
    participant C1 as coordinator-1 (líder)
    participant K as Kafka
    participant C2 as coordinator-2 (standby)
    participant N as Consumer Nodes

    loop a cada 2 s
        C1->>K: NODE_HEARTBEAT
        K->>C2: heartbeat de coordinator-1
        N->>K: estado (node-state)
        K->>C1: estado
        K->>C2: estado (grupo próprio: recebe tudo)
    end
    Note over C2: menor id disponível = coordinator-1 → fico em STANDBY
    Note over C1: falha (kill -9)
    C2->>C2: 6 s sem heartbeat → coordinator-1 indisponível
    C2->>C2: menor id disponível = coordinator-2 → LÍDER
    C2->>K: ronda imediata (ALLOCATION_PROPOSED ...)
    Note over C1: reinício → 6 s a ouvir a rede
    C1->>K: NODE_HEARTBEAT
    K->>C2: heartbeat de coordinator-1
    C2->>C2: coordinator-1 tem id menor → volta a STANDBY
    C1->>C1: fim da escuta → LÍDER (failback)
```

---

## 9. Estados de uma alocação

```mermaid
stateDiagram-v2
    [*] --> PROPOSED: Coordinator publica proposta
    PROPOSED --> PROPOSED: uma das partes aceitou
    PROPOSED --> CONFIRMED: fornecedor E consumidor aceitaram
    PROPOSED --> REJECTED: alguma parte recusou
    REJECTED --> [*]: compensação + nova ronda
    CONFIRMED --> [*]: substituída pela ronda seguinte
```
