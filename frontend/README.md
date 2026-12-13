# Frontend Angular — Energia Distribuída

Aplicação Angular 21 (standalone components, signals, novo control flow `@if/@for`).

## Correr em desenvolvimento
```bash
npm install          # só a primeira vez
npx ng serve         # http://localhost:4200
```
Os serviços Spring Boot têm de estar a correr (Coordinator 8080, Central 8090, nós 8081+).

## Estrutura
```
src/app/
├── core/
│   ├── config.ts              endereços dos Coordinators (failover) e da Central
│   ├── models.ts              interfaces TypeScript = JSON das APIs REST
│   ├── coordinator.service.ts descobre o líder (/api/leader) e segue-o se mudar
│   ├── node.service.ts        API de um Consumer Node (URL descoberto via Coordinator)
│   ├── central.service.ts     API da Central
│   └── errors.ts              mensagens de erro do backend
└── pages/
    ├── dashboard/             rede, excedentes/défices, rondas, alocações, líder
    ├── node/                  dispositivos, balanço, partilha, hora simulada
    └── central/               parâmetros da Central em execução
```

## Conceitos usados
- **Componentes standalone** com `imports` próprios (sem NgModule).
- **Signals** (`signal`, `computed`): estado do ecrã; o Angular actualiza só o que depende deles (aplicação *zoneless*).
- **HttpClient + RxJS**: `timer` (polling a cada 2 s), `switchMap`, `forkJoin`, `catchError`, `takeUntilDestroyed`.
- **Router** com `withComponentInputBinding()`: o `:id` da rota chega ao componente como `input()`.
- **Reactive Forms** (`FormBuilder`, `Validators`), com campos diferentes conforme o tipo de dispositivo.
- **Descoberta dinâmica**: os nós anunciam o seu URL no heartbeat (Kafka) → Coordinator → `/api/network` → frontend.
- **Failover no cliente**: se o Coordinator líder deixar de responder, o frontend pergunta a todos e passa a usar o novo líder.
