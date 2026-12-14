import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { forkJoin, switchMap, timer } from 'rxjs';
import { CONFIG } from '../../core/config';
import { CoordinatorService } from '../../core/coordinator.service';
import { NetworkNode, RoundView } from '../../core/models';
import { errorMessage } from '../../core/errors';
import { LauncherPanel } from '../../experimental/launcher-panel';

/**
 * Dashboard da rede: participantes, excedentes/défices, última ronda de alocação e líder.
 * Actualiza-se sozinho a cada 2 s (polling) e segue o Coordinator líder (failover).
 */
@Component({
  selector: 'app-dashboard',
  imports: [DecimalPipe, DatePipe, RouterLink, LauncherPanel],
  templateUrl: './dashboard.html',
})
export class Dashboard {
  private readonly coordinator = inject(CoordinatorService);

  // Estado do ecrã em SIGNALS: quando mudam, o Angular actualiza só o que depende deles.
  readonly nodes = signal<NetworkNode[]>([]);
  readonly round = signal<RoundView | null>(null);
  readonly error = signal<string | null>(null);
  readonly leader = this.coordinator.leaderView;
  readonly leaderUrl = this.coordinator.leaderUrl;

  // Valores DERIVADOS (computed): recalculados automaticamente quando "nodes" muda.
  readonly consumers = computed(() => this.nodes().filter(n => n.role === 'CONSUMER_NODE' && n.available));
  readonly central = computed(() => this.nodes().find(n => n.role === 'CENTRAL') ?? null);
  readonly totalSurplus = computed(() => this.consumers().reduce((s, n) => s + n.surplusKwh, 0));
  readonly totalDeficit = computed(() => this.consumers().reduce((s, n) => s + n.deficitKwh, 0));
  readonly availableCount = computed(() => this.nodes().filter(n => n.available).length);

  constructor() {
    timer(0, CONFIG.refreshMs).pipe(
      switchMap(() => this.coordinator.refreshLeader()),
      switchMap(() => forkJoin({ nodes: this.coordinator.network(), round: this.coordinator.currentRound() })),
      takeUntilDestroyed(),           // pára o polling quando o utilizador sai da página
    ).subscribe({
      next: ({ nodes, round }) => { this.nodes.set(nodes); this.round.set(round); this.error.set(null); },
      error: err => this.error.set(errorMessage(err)),
    });
  }

  forceRound(): void {
    this.coordinator.forceRound().subscribe({
      next: r => this.round.set(r),
      error: err => this.error.set(errorMessage(err)),
    });
  }

  roleLabel(role: string): string {
    return role === 'CONSUMER_NODE' ? 'Consumer Node' : role === 'CENTRAL' ? 'Central' : 'Coordinator';
  }

  statusLabel(status: string): string {
    return status === 'PROPOSED' ? 'proposta' : status === 'CONFIRMED' ? 'confirmada' : 'recusada';
  }
}
