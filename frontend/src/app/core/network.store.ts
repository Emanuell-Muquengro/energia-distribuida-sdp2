import { Injectable, computed, inject, signal } from '@angular/core';
import { forkJoin, switchMap, timer } from 'rxjs';
import { CONFIG } from './config';
import { CoordinatorService } from './coordinator.service';
import { NetworkNode, RoundView } from './models';
import { errorMessage } from './errors';

/**
 * ESTADO PARTILHADO da rede (padrão "store" com signals).
 * Um único ciclo de polling (a cada 2 s) alimenta todas as páginas e a barra lateral,
 * em vez de cada componente fazer os seus próprios pedidos ao Coordinator.
 */
@Injectable({ providedIn: 'root' })
export class NetworkStore {
  private readonly coordinator = inject(CoordinatorService);

  readonly nodes = signal<NetworkNode[]>([]);
  readonly round = signal<RoundView | null>(null);
  readonly error = signal<string | null>(null);
  readonly lastUpdate = signal<Date | null>(null);
  readonly leader = this.coordinator.leaderView;
  readonly leaderUrl = this.coordinator.leaderUrl;

  readonly consumerNodes = computed(() => this.nodes().filter(n => n.role === 'CONSUMER_NODE'));
  readonly availableConsumers = computed(() => this.consumerNodes().filter(n => n.available));
  readonly central = computed(() => this.nodes().find(n => n.role === 'CENTRAL') ?? null);
  readonly totalSurplus = computed(() => this.availableConsumers().reduce((s, n) => s + n.surplusKwh, 0));
  readonly totalDeficit = computed(() => this.availableConsumers().reduce((s, n) => s + n.deficitKwh, 0));

  private started = false;

  /** Arranca o polling (chamado uma vez pelo componente raiz). */
  start(): void {
    if (this.started) return;
    this.started = true;
    timer(0, CONFIG.refreshMs).pipe(
      switchMap(() => this.coordinator.refreshLeader()),
      switchMap(() => forkJoin({ nodes: this.coordinator.network(), round: this.coordinator.currentRound() })),
    ).subscribe({
      next: ({ nodes, round }) => this.apply(nodes, round),
      error: err => { this.error.set(errorMessage(err)); this.started = false; setTimeout(() => this.start(), CONFIG.refreshMs); },
    });
  }

  /** Actualização imediata (ex.: depois de forçar uma ronda). */
  setRound(round: RoundView): void {
    this.round.set(round);
  }

  node(id: string): NetworkNode | null {
    return this.nodes().find(n => n.id === id) ?? null;
  }

  private apply(nodes: NetworkNode[], round: RoundView | null): void {
    this.nodes.set(nodes);
    this.round.set(round);
    this.error.set(null);
    this.lastUpdate.set(new Date());
  }
}
