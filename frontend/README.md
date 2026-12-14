# Frontend Angular — Energia Distribuída

Aplicação Angular 21 (standalone components, signals, novo control flow `@if/@for`).

## Correr em desenvolvimento
```bash
npm install          # só a primeira vez
npx ng serve         # http://localhost:4200
```
Os serviços Spring Boot têm de estar a correr (Coordinator 8080, Central 8090, nós 8081+).
Esses serviços só expõem a API REST; a única interface é esta, em http://localhost:4200.

## Estrutura
```
src/app/
├── core/
│   ├── config.ts              endereços dos Coordinators (failover) e da Central
│   ├── models.ts              interfaces TypeScript = JSON das APIs REST
│   ├── coordinator.service.ts descobre o líder (/api/leader) e segue-o se mudar
│   ├── node.service.ts        API de um Consumer Node (URL descoberto via Coordinator)
│   ├── central.service.ts     API da Central
│   ├── network.store.ts       estado partilhado da rede (um só polling para toda a app)
│   └── errors.ts              mensagens de erro do backend
├── shared/
│   ├── network-map.ts         mapa SVG: nós à volta da Central, setas = alocações da ronda
│   ├── icon.ts                ícones SVG próprios (funciona sem internet)
│   └── toast.service.ts       notificações de confirmação/erro das acções
├── app.ts / app.html          esqueleto: barra lateral com os nós em tempo real + páginas
└── pages/
    ├── dashboard/             indicadores, mapa, ronda actual, tabela de participantes
    ├── node/                  dispositivos, balanço, partilha, hora simulada
    ├── coordinators/          instâncias do Coordinator: líder, em espera, em baixo; mudanças de líder
    └── central/               parâmetros da Central e cenários de demonstração
```

## Leitura visual
- Verde = excedente, vermelho = défice, azul = Central, cinzento tracejado = sem heartbeat.
  A cor nunca aparece sozinha: há sempre o sinal (+/−), o valor e um texto.
- No mapa, a seta tracejada animada vai do fornecedor para o consumidor (verde = confirmada, âmbar = proposta).
- A barra de balanço na tabela cresce para a direita com excedente e para a esquerda com défice.

## Conceitos usados
- **Componentes standalone** com `imports` próprios (sem NgModule).
- **Signals** (`signal`, `computed`): estado do ecrã; o Angular actualiza só o que depende deles (aplicação *zoneless*).
- **Store com signals** (`NetworkStore`, `providedIn: 'root'`): um serviço singleton guarda o estado da rede; a barra lateral e o dashboard leem os mesmos signals.
- **HttpClient + RxJS**: `timer` (polling a cada 2 s), `switchMap`, `forkJoin`, `catchError`, `takeUntilDestroyed`.
- **Router** com `withComponentInputBinding()`: o `:id` da rota chega ao componente como `input()`.
- **Reactive Forms** (`FormBuilder`, `Validators`), com campos diferentes conforme o tipo de dispositivo.
- **Descoberta dinâmica**: os nós anunciam o seu URL no heartbeat (Kafka) → Coordinator → `/api/network` → frontend.
- **Failover no cliente**: se o Coordinator líder deixar de responder, o frontend pergunta a todos e passa a usar o novo líder.
