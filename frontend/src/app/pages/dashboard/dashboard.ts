import { Component, computed, inject, signal } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink } from '@angular/router';
import { CoordinatorService } from '../../core/coordinator.service';
import { NetworkStore } from '../../core/network.store';
import { NetworkNode } from '../../core/models';
import { errorMessage } from '../../core/errors';
import { NetworkMap } from '../../shared/network-map';
import { Icon } from '../../shared/icon';
import { ToastService } from '../../shared/toast.service';

/**
 * Visão geral da rede: indicadores, mapa vivo, ronda de alocação actual e tabela de participantes.
 * Os dados vêm do NetworkStore (polling partilhado a cada 2 s, com failover entre Coordinators).
 */
@Component({
  selector: 'app-dashboard',
  imports: [DecimalPipe, DatePipe, RouterLink, NetworkMap, Icon],
  templateUrl: './dashboard.html',
  styleUrl: './dashboard.css',
})
export class Dashboard {
  private readonly coordinator = inject(CoordinatorService);
  private readonly toasts = inject(ToastService);
  protected readonly store = inject(NetworkStore);

  readonly forcing = signal(false);

  /** Maior valor absoluto de balanço → escala comum para as barras da tabela. */
  readonly scale = computed(() =>
    Math.max(1, ...this.store.nodes().map(n => Math.max(n.surplusKwh, n.deficitKwh))));

  readonly roundAllocations = computed(() => this.store.round()?.allocations ?? []);

  forceRound(): void {
    this.forcing.set(true);
    this.coordinator.forceRound().subscribe({
      next: r => { this.store.setRound(r); this.forcing.set(false); this.toasts.ok('Ronda de alocação iniciada'); },
      error: err => { this.forcing.set(false); this.toasts.error(errorMessage(err)); },
    });
  }

  barWidth(kwh: number): string {
    return `${Math.min(50, (kwh / this.scale()) * 50)}%`;
  }

  roleLabel(role: string): string {
    return role === 'CONSUMER_NODE' ? 'Consumer Node' : role === 'CENTRAL' ? 'Central' : 'Coordinator';
  }

  statusLabel(status: string): string {
    return status === 'PROPOSED' ? 'Proposta' : status === 'CONFIRMED' ? 'Confirmada' : 'Recusada';
  }

  statusClass(status: string): string {
    return status === 'CONFIRMED' ? 'ok' : status === 'PROPOSED' ? 'warn' : 'bad';
  }

  nameOf(id: string): string {
    return this.store.nodes().find((n: NetworkNode) => n.id === id)?.name ?? id;
  }
}
