# Contratos de Comunicação Kafka

Todos os componentes comunicam **exclusivamente** através do Apache Kafka (modo KRaft).
As mensagens são texto **JSON** com um envelope comum. O código dos contratos está no módulo
`contracts` (`ao.ucan.energia.contracts`), mas qualquer serviço noutra linguagem que respeite
este documento pode participar na rede.

---

## 1. Tópicos

| Tópico | Partições | Chave | Eventos | Produtores | Consumidores |
|--------|-----------|-------|---------|------------|--------------|
| `energy.node-state` | 3 | `sourceId` | `ENERGY_PRODUCTION_UPDATED`, `ENERGY_CONSUMPTION_UPDATED`, `ENERGY_STORAGE_UPDATED`, `ENERGY_SURPLUS_DETECTED`, `ENERGY_DEFICIT_DETECTED` | Consumer Nodes, Central | Coordinator |
| `energy.market` | 3 | `sourceId` | `ENERGY_REQUEST_CREATED`, `ENERGY_OFFER_CREATED` | Coordinator (pedidos), Central (ofertas) | Central (pedidos), Coordinator (ofertas) |
| `energy.allocations` | 3 | `sourceId` | `ENERGY_ALLOCATION_PROPOSED`, `ENERGY_ALLOCATION_CONFIRMED` | Coordinator (propostas), Nós e Central (confirmações) | Nós, Central, Coordinator |
| `energy.node-status` | 3 | `sourceId` | `NODE_HEARTBEAT`, `ENERGY_NODE_UNAVAILABLE`, `ENERGY_NODE_RECOVERED` | Todos (heartbeat), Coordinator (falhas) | Coordinator |

Os tópicos são criados no arranque por qualquer serviço (`KafkaTopicsConfig`), com replicação 1
(ambiente de demonstração com um único broker).

### Grupos de consumidores

| Grupo | Quem | Porquê |
|-------|------|--------|
| `coordinator-1`, `coordinator-2`… | Cada instância do Coordinator (3 threads por tópico) | **Um grupo por instância** → cada Coordinator recebe todos os eventos e tem o estado completo (failover). As 3 partições são processadas em paralelo |
| `central` | Central | — |
| `<node-id>` (ex.: `node-a`) | Cada Consumer Node | **Um grupo por nó** → cada nó recebe **todas** as mensagens do tópico (difusão) e filtra as que lhe dizem respeito |

---

## 2. Envelope comum

```json
{
  "eventId": "3f6c2a9e-1b7d-4c55-9a51-0c2e8f4d7b10",
  "type": "ENERGY_DEFICIT_DETECTED",
  "sourceId": "node-b",
  "sourceRole": "CONSUMER_NODE",
  "sequence": 1797108000123456,
  "occurredAt": "2026-12-13T10:15:30.123Z",
  "correlationId": null,
  "payload": { "deficitKwh": 0.8, "unmetByPriority": [ { "priority": 3, "kwh": 0.7 }, { "priority": 4, "kwh": 0.1 } ] }
}
```

| Campo | Tipo | Significado |
|-------|------|-------------|
| `eventId` | UUID | Identificador **único** da mensagem → detecção de **duplicados** |
| `type` | enum | Tipo do evento; diz como interpretar o `payload` |
| `sourceId` | string | Emissor (`node-a`, `central`, `coordinator`); é também a **chave de partição** |
| `sourceRole` | enum | `CONSUMER_NODE`, `COORDINATOR` ou `CENTRAL` |
| `sequence` | long | Número **crescente** por emissor → detecção de eventos **atrasados / fora de ordem**. Começa no instante de arranque (µs), por isso continua a crescer após reinícios |
| `occurredAt` | ISO-8601 | Instante no relógio do emissor (informativo; o Coordinator usa o seu próprio relógio para decisões) |
| `correlationId` | string \| null | Liga eventos da mesma operação: o id da **ronda de alocação** (`R7-mbx3k2`) acompanha pedido → oferta → propostas → confirmações |
| `payload` | objecto | Conteúdo específico do tipo (secção 3) |

**Unidades:** potência em **kW**, energia em **kWh** (no intervalo de cálculo, 1 h por defeito).
**Prioridade:** inteiro de 1 (mais importante) a 5 (menos importante).

---

## 3. Eventos e payloads

### 3.1 `energy.node-state` — estado dos participantes

Publicados por cada nó **sempre que um dispositivo muda**, quando a hora simulada muda e
**periodicamente (10 s)**. A Central publica os seus a cada 10 s e quando é reconfigurada.

| Evento | Payload | Exemplo |
|--------|---------|---------|
| `ENERGY_PRODUCTION_UPDATED` | `capacityKw`, `currentProductionKw`, `producedKwh` | `{"capacityKw":7.0,"currentProductionKw":7.0,"producedKwh":7.0}` |
| `ENERGY_CONSUMPTION_UPDATED` | `currentDemandKw`, `consumedKwh`, `demandByPriority[]` | `{"currentDemandKw":1.8,"consumedKwh":1.8,"demandByPriority":[{"priority":1,"kwh":0.2},{"priority":3,"kwh":1.5},{"priority":4,"kwh":0.1}]}` |
| `ENERGY_STORAGE_UPDATED` | `capacityKwh`, `storedKwh`, `minReserveKwh`, `maxChargeKw`, `maxDischargeKw` | `{"capacityKwh":5.0,"storedKwh":2.0,"minReserveKwh":1.0,"maxChargeKw":2.0,"maxDischargeKw":2.0}` |
| `ENERGY_SURPLUS_DETECTED` | `surplusKwh` | `{"surplusKwh":4.7}` — **0 significa equilibrado** (limpa um défice anterior). Na Central = energia disponível para fornecer |
| `ENERGY_DEFICIT_DETECTED` | `deficitKwh`, `unmetByPriority[]` | ver envelope acima |

**Processamento (Coordinator):** actualiza a sua cópia do estado do nó; se o excedente/défice
mudou, marca a rede como "alterada" → nova ronda de alocação em ≤ 3 s.

### 3.2 `energy.market` — pedidos e ofertas

| Evento | Payload | Produtor → Consumidor |
|--------|---------|-----------------------|
| `ENERGY_REQUEST_CREATED` | `requestId`, `requesterId`, `kwh`, `priority` | Coordinator → Central |
| `ENERGY_OFFER_CREATED` | `offerId`, `providerId`, `kwh`, `inReplyToRequestId` | Central → Coordinator |

```json
{"requestId":"R7-mbx3k2-REQ","requesterId":"coordinator-1","kwh":2.3,"priority":3}
{"offerId":"a81f09c2","providerId":"central","kwh":2.3,"inReplyToRequestId":"R7-mbx3k2-REQ"}
```

**Processamento:**
- A Central oferece `min(pedido, disponível)`, com
  `disponível = min(limite de fornecimento × h, produção × h + (armazenado − reserva mínima))`.
  Pode ser uma **oferta parcial**.
- O Coordinator só aceita a oferta se `inReplyToRequestId` corresponder ao pedido da **ronda actual**
  (ofertas de rondas já substituídas são ignoradas). Sem resposta em **5 s** → timeout →
  o défice restante é tratado como insuficiência.

### 3.3 `energy.allocations` — propostas e confirmações

| Evento | Payload |
|--------|---------|
| `ENERGY_ALLOCATION_PROPOSED` | `allocationId`, `roundId`, `providerId`, `consumerId`, `kwh`, `priority` |
| `ENERGY_ALLOCATION_CONFIRMED` | `allocationId`, `participantId`, `accepted`, `reason` |

```json
{"allocationId":"5c1e2b7a","roundId":"R7-mbx3k2","providerId":"node-a","consumerId":"node-b","kwh":3.0,"priority":3}
{"allocationId":"5c1e2b7a","participantId":"node-a","accepted":true,"reason":"excedente reservado"}
```

**Processamento:**
- Cada alocação precisa da confirmação do **fornecedor** e do **consumidor**.
- O fornecedor **recusa** se o seu excedente actual (menos o que já reservou nesta ronda) não chegar.
- **Saga (compensação):** se um participante recusa, o outro — que pode já ter aceite — desfaz a sua
  parte ao ver o `ENERGY_ALLOCATION_CONFIRMED` com `accepted=false`. Se a recusa chegar **antes** da
  proposta (partições diferentes), o id fica registado e a proposta é recusada quando chegar.
- O Coordinator marca a alocação como `CONFIRMED` (ambos aceitaram) ou `REJECTED` (algum recusou)
  e, numa recusa, agenda nova ronda.
- Uma ronda nova **substitui** a anterior (a alocação é sempre para o intervalo actual).

### 3.4 `energy.node-status` — disponibilidade

| Evento | Payload | Quando |
|--------|---------|--------|
| `NODE_HEARTBEAT` | `role`, `name`, `url` | Todos os participantes, a cada **2 s**. Os heartbeats com `role = COORDINATOR` servem também para a **eleição de líder** |
| `ENERGY_NODE_UNAVAILABLE` | `nodeId`, `lastSeen` | Coordinator **líder**, após **6 s** sem heartbeat (3 perdidos) |
| `ENERGY_NODE_RECOVERED` | `nodeId` | Coordinator **líder**, ao receber heartbeat de um nó indisponível |

`NODE_HEARTBEAT` e `ENERGY_NODE_RECOVERED` são extensões nossas aos eventos sugeridos no enunciado,
necessárias para a detecção e recuperação de falhas.

---

## 4. Regras gerais de processamento

| Situação | Regra | Implementação |
|----------|-------|---------------|
| **Mensagem duplicada** (Kafka entrega "pelo menos uma vez") | `eventId` já processado → ignorar | `EventGuard` (memória dos últimos 10 000 ids) |
| **Mensagem atrasada / fora de ordem** | `sequence` ≤ última processada para (emissor, tipo) → ignorar | `EventGuard` (`ConcurrentHashMap.compute`, atómico) |
| **Ordem** | Garantida por emissor e tópico (chave = `sourceId` → mesma partição) | `EventPublisher` |
| **Ordem entre emissores diferentes** | **Não** garantida → os consumidores toleram (ex.: recusa antes da proposta) | `AllocationLedger.cancelled` |
| **Campos desconhecidos** | Ignorados → um emissor com versão mais nova do contrato não parte os outros | `EventCodec` (`FAIL_ON_UNKNOWN_PROPERTIES` desligado) |
| **Durabilidade** | `acks=all` + produtor idempotente | `application.yml` |
| **Estado perdido** (reinício do Coordinator) | Reconstruído pelo refresh periódico (10 s) dos nós | `BalanceService.periodicRefresh` |
| **Mensagem não destinada a mim** | Cada nó recebe todas as alocações e ignora as que não o envolvem | `AllocationListener` |
