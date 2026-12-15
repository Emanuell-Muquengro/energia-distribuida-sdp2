# Documentação Técnica — Sistema de Gestão de Compartilhamento Distribuído de Energia

**Unidade Curricular:** Sistemas Distribuídos e Paralelos II — UCAN
**Docente:** Eng. Domingos M. Fernando
**Estudante:** Emanuel T. C. Muquengro

> Documentos relacionados: [Contratos Kafka](CONTRATOS-KAFKA.md) · [Diagramas](DIAGRAMAS.md) ·
> [Instruções de execução](../README.md)

---

## 1. Visão geral

A plataforma simula uma **comunidade energética** em que unidades independentes (residências, escolas,
centros de saúde…) produzem, consomem e armazenam energia. Um **Coordinator** identifica excedentes e
défices e distribui os recursos; uma **Production & Reserve Central** fornece energia quando os
excedentes da comunidade não chegam.

Cada componente é um **processo independente** (JVM própria, JAR próprio, container próprio) e a
comunicação entre componentes faz-se **apenas por mensagens Apache Kafka**. Não existem chamadas
directas entre serviços, nem base de dados partilhada.

| Componente | Quantidade | Responsabilidade | Estado próprio |
|------------|-----------|------------------|----------------|
| **Consumer Node** | N (mínimo 2) | Gere dispositivos de consumo, produção e armazenamento; calcula o balanço local; publica o seu estado; aceita/recusa alocações | Base H2 própria (`./data/<node-id>`) |
| **Coordinator** | 1 ou mais (1 líder + N em standby) | Recolhe o estado da rede; detecta falhas; calcula alocações por prioridade; pede energia à Central; regista rondas | Memória (reconstruível a partir dos eventos) |
| **Production & Reserve Central** | 1 | Produção e reserva central simuladas; responde a pedidos com ofertas | Memória + configuração |
| **Frontend Angular** | 1 | Interface: dashboard da rede, gestão de dispositivos de cada nó, parâmetros da Central | Nenhum (lê as APIs REST) |
| **Apache Kafka** | 1 broker (KRaft) | Transporte de eventos entre todos os componentes | Logs de tópicos |

---

## 2. Tecnologias

| Tecnologia | Versão | Uso |
|------------|--------|-----|
| Java | 21 | Linguagem |
| Spring Boot | 4.1.2 | Base de todos os serviços (auto-configuração, servidor embutido, Actuator) |
| Spring Kafka | 4.x | Produção/consumo de eventos (`KafkaTemplate`, `@KafkaListener`) |
| Jackson | 3 | Serialização JSON dos eventos |
| Spring Data JPA + H2 | — | Persistência dos dispositivos em cada nó |
| Apache Kafka | 4.1 (KRaft) | Broker de mensagens (sem Zookeeper) |
| Angular | 21 | Frontend (standalone components, signals, reactive forms, HttpClient/RxJS) |
| Docker Compose | v2 | Ambiente de execução reproduzível |
| JUnit | 6 | Testes |

---

## 3. Organização do código

Projecto **Maven multi-módulo** num único repositório:

```
energia-distribuida/
├── contracts/       biblioteca: envelope, tipos de evento, payloads, tópicos, EventPublisher, EventGuard
├── consumer-node/   device/ (CRUD JPA) · balance/ (cálculo) · network/ (alocações + Saga) · web/
├── coordinator/     participants/ (heartbeat, falhas) · network/ (estado da rede) · allocation/ (motor + rondas)
├── central/         estado, pedidos/ofertas, configuração em tempo de execução
├── frontend/        Angular: core/ (serviços HTTP, modelos) · pages/ (dashboard, nó, central)
├── scripts/         arranque da rede, testes de falha, duplicados e carga
└── docs/            esta documentação
```

Dentro de cada serviço usa-se **package-by-feature** (organização por funcionalidade) e, dentro de
cada funcionalidade, a separação em camadas: **Controller** (HTTP, DTOs) → **Service** (regras de
negócio, transacções) → **Repository** (Spring Data JPA). Injecção de dependências sempre por construtor.

---

## 4. Decisões técnicas

| # | Decisão | Alternativas | Justificação |
|---|---------|--------------|--------------|
| D1 | **Kafka como único meio de comunicação** entre componentes | REST síncrono entre serviços | Exigido pelo enunciado; desacopla no tempo (o destinatário pode estar em baixo), permite difusão e reprocessamento |
| D2 | **Um JAR para todos os Consumer Nodes**, identidade por configuração (`node-id`) | Um projecto por nó | Adicionar nós sem alterar código (requisito "Autonomia e configuração dinâmica") |
| D3 | **Base H2 em ficheiro por nó** | MongoDB/PostgreSQL partilhado | *Database per service*; o nó arranca sozinho e não perde os dispositivos após falha |
| D4 | **Envelope JSON comum** com `eventId`, `sequence`, `correlationId` | Payloads soltos | Detecção de duplicados, de atrasos e rastreio de operações |
| D5 | **Chave de partição = emissor** | Sem chave | Ordem garantida por emissor; 3 partições permitem paralelismo entre emissores |
| D6 | **Um grupo Kafka por nó** | Grupo comum | Cada nó tem de receber todas as propostas (difusão) |
| D7 | **Alocação em rondas, por prioridade, algoritmo guloso** | Optimização exacta (programação linear) | Simples, determinístico, explicável; 2 000 nós em ~40 ms (teste de carga) |
| D8 | **Pedido à Central assíncrono com timeout** | Pedido síncrono bloqueante | O Coordinator não bloqueia; se a Central não responder em 5 s, trata como insuficiência |
| D9 | **Confirmação dupla + Saga coreografada** | Transacção distribuída (2PC) | 2PC bloqueia e exige coordenador de transacções; a Saga mantém os serviços independentes |
| D10 | **Detecção de falhas por heartbeat + timeout** | *Health check* HTTP | Não exige conhecer endereços dos nós; funciona só com Kafka |
| D11 | **Sem Spring Cloud (Eureka, Gateway, Circuit Breaker, Feign)** | Usar como na aula | Essas ferramentas resolvem problemas de chamadas **HTTP síncronas** entre serviços, que este sistema não tem. Os mesmos conceitos aparecem na forma Kafka (ver tabela abaixo) |
| D12 | **Monorepo multi-módulo** | Repositórios separados | Projecto individual; o compilador garante a consistência do contrato. A execução é igualmente independente |
| D14 | **Frontend Angular único** que descobre os nós através do Coordinator | Uma página por serviço; lista fixa de nós no frontend | Uma só interface para a rede; adicionar nós continua a não exigir alterar código (nem do frontend): cada nó anuncia o seu URL no heartbeat. O frontend segue o Coordinator líder (failover no cliente). CORS configurado em cada serviço |
| D13 | **Failover activo-passivo do Coordinator** com eleição pelo menor id | Coordinator único; vários no mesmo grupo Kafka; consenso (Raft) | O enunciado admite "mínimo 1". Vários Coordinators no **mesmo** grupo dividiriam as partições e cada um veria só parte da rede; por isso cada instância tem o **seu** grupo (estado completo, *hot standby*) e só o líder age. A eleição usa os heartbeats existentes, sem mensagens extra |

**Conceitos da aula e onde aparecem neste sistema (D11):**

| Conceito (ferramenta da aula) | Equivalente neste sistema |
|-------------------------------|---------------------------|
| Descoberta de serviços (Eureka) | Desnecessária: todos conhecem apenas o endereço do broker Kafka |
| Balanceamento (LoadBalancer) | Partições Kafka + grupos de consumidores |
| Circuit Breaker / fallback | Timeout de 5 s à Central → fallback "insuficiência"; nós indisponíveis excluídos das rondas |
| Retry | Produtor Kafka com `retries` e idempotência (`acks=all`) |
| Rastreamento distribuído (Sleuth/Zipkin) | `correlationId` = id da ronda, presente em pedido, oferta, propostas e confirmações |
| Configuração externalizada / Profiles | `application.yml` + argumentos/variáveis por instância + profile `docker` |
| Health checks (Actuator) | `/actuator/health` em todos os serviços |

---

## 5. Regras de negócio

### 5.1 Balanço local (Consumer Node — `BalanceCalculator`)

Para o intervalo actual (1 h por defeito):

1. **Consumo** (kWh) = Σ potência (kW) × fracção de uso × horas — só dispositivos **activos** e **dentro
   do seu horário** (perfil de utilização). A potência nominal **não** é tratada como consumo contínuo.
2. **Produção** (kWh) = Σ produção actual (kW) × horas, limitada à capacidade.
3. **Excedente** → carrega primeiro as baterias (limitado pelo limite de carga e espaço livre); o resto
   é **excedente disponibilizável**.
4. **Défice** → usa as baterias **acima da reserva mínima** (limitado pelo limite de descarga); o resto é
   **défice** a pedir à rede.
5. A energia local é atribuída **por prioridade** (1 primeiro) → `unmetByPriority` indica que
   prioridades ficam por satisfazer.

### 5.2 Alocação (Coordinator — `AllocationEngine`)

Uma ronda é executada (no máximo a cada 3 s) sempre que algo relevante muda na rede:

1. **Fotografia** dos Consumer Nodes disponíveis.
2. **Fase 1 — entre nós:** todas as necessidades são ordenadas por **prioridade** (1 primeiro, empate
   pelo id do nó); cada uma é coberta pelos fornecedores com **mais excedente** primeiro. Um nó nunca
   fornece a si próprio.
3. **Fase 2 — Central:** o défice restante é pedido à Central, que oferece o que pode; a oferta é
   distribuída pela mesma ordem de prioridade.
4. **Insuficiência:** o que ficar sem energia é registado e mostrado. Como a distribuição segue a ordem de
   prioridade, são sempre as **prioridades mais baixas** que ficam por satisfazer.
5. Cada alocação é **proposta** e só fica **confirmada** quando o fornecedor e o consumidor aceitam.

### 5.3 Central

Energia disponível = `min(limite de fornecimento × h, produção × h + (armazenado − reserva mínima))`.
Parâmetros alteráveis em execução (`PUT /api/central`).

---

## 6. Concorrência e sincronização

| Onde | Problema | Solução |
|------|----------|---------|
| Coordinator — listeners Kafka | 3 threads por tópico (uma por partição) actualizam o estado ao mesmo tempo | `ConcurrentHashMap.compute` (actualização atómica por nó) + records **imutáveis** |
| Coordinator — rondas | Várias mudanças simultâneas não devem originar várias rondas em paralelo | Flag `dirty` com `AtomicBoolean.compareAndSet` → cada mudança é consumida por **uma** ronda; rondas numa só thread agendada |
| Coordinator — `AllocationCoordinator` | Rondas (agendador), ofertas e confirmações (listeners) e API REST mexem na mesma ronda | Métodos `synchronized` (exclusão mútua) |
| Coordinator — `ParticipantRegistry` | Heartbeat e detector de falhas sobre o mesmo nó | `compute`/`computeIfPresent` atómicos → transição indisponível/recuperado detectada **uma** vez |
| Consumer Node — `BalanceService` | Pedido REST e refresh periódico a calcular ao mesmo tempo | `synchronized`: um estado antigo nunca é publicado com sequência mais nova |
| Consumer Node — `AllocationLedger` | Várias propostas simultâneas ao mesmo fornecedor | `synchronized`: nunca promete mais do que o excedente |
| Consumer Node — publicação | Só anunciar à rede o que foi gravado | `@TransactionalEventListener(AFTER_COMMIT)` |
| Todos — `EventPublisher` | Sequência única por emissor com várias threads | `AtomicLong` |
| Todos — `EventGuard` | Mesma mensagem processada por várias threads | Conjunto de ids sincronizado + `compute` atómico |

Cada uma destas garantias tem um **teste de concorrência** (ver secção 9).

---

## 7. Consistência (Teorema CAP)

O sistema privilegia **disponibilidade e tolerância a partições (AP)** com **consistência eventual**:

- Cada nó é a **fonte de verdade** do seu próprio estado; o Coordinator mantém uma **cópia** que
  converge através dos eventos (e do refresh periódico).
- Entre a fotografia da ronda e a confirmação, o estado de um nó pode mudar. Em vez de bloquear
  (consistência forte), o fornecedor **verifica de novo** e pode recusar → **Saga** desfaz a parte já
  aceite pelo consumidor → nova ronda.
- Onde é preciso **consistência forte local** (não prometer mais energia do que se tem), usa-se
  exclusão mútua dentro do nó (`AllocationLedger`).

---

## 8. Tolerância a falhas

| Falha | Detecção | Recuperação |
|-------|----------|-------------|
| Consumer Node cai | Sem heartbeat durante 6 s → `ENERGY_NODE_UNAVAILABLE` | Excluído das rondas; ao voltar → `ENERGY_NODE_RECOVERED`, dispositivos recuperados da H2, estado republicado |
| Central cai | Sem heartbeat / sem oferta em 5 s | Ronda termina com insuficiência registada; volta a ser usada quando recuperar |
| Coordinator líder cai | Os outros Coordinators deixam de receber o seu heartbeat (6 s) | **Failover:** o standby de menor id assume a liderança e faz logo uma ronda — já tinha o estado completo. Sem standby: os nós continuam a funcionar e, ao reiniciar, o estado reconstrói-se em ≤ 10 s |
| Mensagem duplicada | `eventId` repetido | Ignorada (`EventGuard`) |
| Mensagem atrasada | `sequence` antiga | Ignorada (`EventGuard`) |
| Recusa depois de aceitação | `ALLOCATION_CONFIRMED` com `accepted=false` | **Compensação (Saga)** e nova ronda |
| Recusa antes da proposta (ordem entre partições) | id já cancelado | Proposta recusada à chegada |
| Kafka indisponível | Cliente Kafka | Reenvio automático pelo produtor; os serviços continuam a aceitar alterações locais |

### 8.1 Failover do Coordinator (alta disponibilidade)

```
coordinator-1 (LÍDER)      coordinator-2 (STANDBY)
   grupo coordinator-1        grupo coordinator-2      ← cada um recebe TODOS os eventos
   faz rondas, pede à         só mantém o estado
   Central, anuncia falhas    da rede actualizado
```

1. **Eleição:** entre os Coordinators disponíveis (vistos pelos heartbeats), o de **menor id** é líder.
   Não há mensagens de eleição: cada instância chega sozinha à mesma conclusão (determinismo).
2. **Arranque:** uma instância nova "ouve" a rede durante 6 s antes de se candidatar, para não haver dois
   líderes ao mesmo tempo.
3. **Failover:** o líder deixa de enviar heartbeats → após 6 s fica indisponível → o standby passa a ser o
   menor id disponível → assume e faz uma ronda imediata (≈ 7–10 s no total).
4. **Failback:** quando o coordinator-1 volta, retoma a liderança após o período de escuta e o
   coordinator-2 regressa a standby.
5. **Só o líder age:** rondas, pedidos à Central, anúncios `ENERGY_NODE_UNAVAILABLE/RECOVERED` e rondas
   manuais (`POST /api/rounds` num standby devolve `409 Conflict`).

**Limitação (CAP):** numa partição de rede em que os Coordinators não se vêem mas continuam a ver os nós,
ambos se considerariam líderes (*split-brain*) e enviariam propostas em duplicado. A protecção completa
exige um algoritmo de **consenso** (ex.: Raft — o mesmo que o Kafka usa no modo KRaft) ou *fencing tokens*.
Na escolha entre disponibilidade e consistência da liderança, esta implementação privilegia a
**disponibilidade**.

---

## 9. Testes

| Tipo | Testes | O que demonstram |
|------|--------|------------------|
| Funcionais | `BalanceCalculatorTest` (6), `BatteryStepperTest` (3), `AllocationEngineTest` (4) | Exemplos das secções 5 e 9 do enunciado; kW vs kWh; baterias; perfis; prioridades; insuficiência |
| Contrato | `EventCodecTest` (2) | JSON ida-e-volta; campos desconhecidos ignorados |
| Duplicados / atrasos | `EventGuardTest` (3) | Repetidas e antigas ignoradas |
| Concorrência | `EventGuardTest` (2), `ParticipantRegistryConcurrencyTest` (3), `NetworkStateConcurrencyTest` (1), `AllocationLedgerConcurrencyTest` (2) | 16–100 threads simultâneas: uma aceitação, uma detecção, uma ronda, sem sobre-alocação |
| Failover | `LeaderElectionTest` (5) | Líder único, standby, failover quando o líder falha, período de escuta, nós não votam |
| Saga | `AllocationLedgerSagaTest` (3) | Compensação do consumidor e do fornecedor; recusa antes da proposta |
| Carga | `AllocationEngineLoadTest` (1) | 2 000 nós em milissegundos com conservação de energia |
| Sistema (scripts) | `failure-test.sh`, `failover-test.sh`, `duplicate-test.sh`, `load-test.sh` | `kill -9` com medição de detecção/recuperação; republicação real de mensagens; nós extra em execução |

---

## 10. Limitações e trabalho futuro

| Limitação | Melhoria possível |
|-----------|-------------------|
| Eleição de líder sem consenso (risco de *split-brain* em partições de rede) | Raft / ZooKeeper / *lease* com *fencing token* |
| Histórico de rondas só em memória (últimas 10) | Registo persistente de operações (ex.: MongoDB ou tabela JPA) |
| Relógios independentes por nó (hora simulada local) | Coordinator anunciar o intervalo actual, ou sincronização NTP |
| O balanço é uma fotografia por intervalo; as baterias só evoluem quando se clica **Avançar 1 hora** (`POST /api/simulation/advance`, `BatteryStepper`), e só com a energia local, não com a recebida da rede | Avanço automático do tempo com um relógio partilhado, aplicando também as alocações confirmadas no fecho de cada intervalo |
| Um único broker Kafka (replicação 1) | Cluster de 3 brokers com replicação 3 |
| Sem autenticação | Kafka com SASL/TLS; APIs com Spring Security |

---

## 11. Utilização de Inteligência Artificial

Conforme permitido pelo enunciado, foi utilizada a ferramenta **Claude (Anthropic)** como assistente
de desenvolvimento.

| Fase | Contributo da IA | Trabalho do estudante |
|------|------------------|------------------------|
| Análise de requisitos | Leitura do enunciado e do material das aulas; proposta de arquitectura | Validação face às orientações do docente |
| Desenho | Proposta de tópicos, envelope de eventos, algoritmo de alocação | Discussão das alternativas (monólito vs distribuído, multi-módulo, Spring Cloud, Saga) |
| Código | Geração inicial das classes por etapas | Compilação, execução, correcção de erros (ex.: dependência SLF4J), testes manuais das 10 demonstrações |
| Testes | Geração dos testes automáticos e scripts | Execução e verificação dos resultados |
| Documentação | Redacção inicial deste documento e dos diagramas | Revisão |

**A responsabilidade sobre a solução é do estudante**, que deve conseguir explicar e modificar
qualquer parte do código.
