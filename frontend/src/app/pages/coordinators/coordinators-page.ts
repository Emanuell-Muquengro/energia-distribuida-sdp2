import { Component, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { DatePipe } from '@angular/common';
import { switchMap, timer } from 'rxjs';
import { CONFIG } from '../../core/config';
import { CoordinatorService } from '../../core/coordinator.service';
import { LeaderView } from '../../core/models';
import { Icon } from '../../shared/icon';

export type InstanceState = 'LEADER' | 'LISTENING' | 'STANDBY' | 'DOWN';

export interface InstanceView {
  url: string;
  id: string;
  state: InstanceState;
  view: LeaderView | null;
}

export interface LeaderChange { at: Date; text: string; }

/**
 * Estado das instâncias do Coordinator (failover activo-passivo).
 * A cada 2 s pergunta /api/leader a TODAS as instâncias configuradas, e não só ao líder,
 * para mostrar quem lidera, quem está em espera e quem não responde.
 */
@Component({
  selector: 'app-coordinators-page',
  imports: [DatePipe, Icon],
  templateUrl: './coordinators-page.html',
  styleUrl: './coordinators-page.css',
})
export class CoordinatorsPage {
  private readonly coordinator = inject(CoordinatorService);

  readonly instances = signal<InstanceView[]>([]);
  /** Histórico de mudanças de líder visto por esta página (guardado só no navegador). */
  readonly history = signal<LeaderChange[]>([]);
  readonly leaderSince = signal<Date | null>(null);
  readonly loaded = signal(false);

  readonly leaderId = computed(() => this.instances().find(i => i.state === 'LEADER')?.id ?? null);
  readonly upCount = computed(() => this.instances().filter(i => i.state !== 'DOWN').length);

  private lastLeader: string | null | undefined = undefined;
  /** Último id conhecido de cada URL, para continuar a mostrar o nome quando a instância cai. */
  private readonly knownIds = new Map<string, string>();

  constructor() {
    timer(0, CONFIG.refreshMs).pipe(
      switchMap(() => this.coordinator.probeAll()),
      takeUntilDestroyed(),
    ).subscribe(results => {
      const list = results.map((r, i) => this.toInstance(r.url, r.view, i));
      this.instances.set(list);
      this.trackLeader(list);
      this.loaded.set(true);
    });
  }

  private toInstance(url: string, view: LeaderView | null, index: number): InstanceView {
    if (!view) {
      return { url, id: this.knownIds.get(url) ?? `instância ${index + 1}`, state: 'DOWN', view: null };
    }
    this.knownIds.set(url, view.instanceId);
    const state: InstanceState = view.leader ? 'LEADER' : view.listening ? 'LISTENING' : 'STANDBY';
    return { url, id: view.instanceId, state, view };
  }

  /** Regista no histórico sempre que o líder muda (ex.: failover ou failback). */
  private trackLeader(list: InstanceView[]): void {
    const current = list.find(i => i.state === 'LEADER')?.id ?? null;
    if (current === this.lastLeader) return;
    const now = new Date();
    const text = current === null
      ? 'Nenhuma instância é líder neste momento'
      : this.lastLeader === undefined
        ? `${current} é o líder`
        : `${current} assumiu a liderança${this.lastLeader ? ` (antes: ${this.lastLeader})` : ''}`;
    this.history.update(h => [{ at: now, text }, ...h].slice(0, 12));
    this.leaderSince.set(current ? now : null);
    this.lastLeader = current;
  }

  stateLabel(s: InstanceState): string {
    return s === 'LEADER' ? 'Líder' : s === 'LISTENING' ? 'A escutar (arranque)' : s === 'STANDBY' ? 'Em espera' : 'Não responde';
  }

  stateText(i: InstanceView): string {
    switch (i.state) {
      case 'LEADER': return 'Decide as rondas de alocação e publica os eventos de falha e recuperação dos nós.';
      case 'LISTENING': return 'Acabou de arrancar: ouve os heartbeats durante 6 s antes de decidir quem lidera.';
      case 'STANDBY': return 'Recebe todos os eventos e mantém o estado da rede actualizado, mas não decide nada.';
      default: return 'Sem resposta em /api/leader. Se for o líder, a outra instância assume em cerca de 6 s.';
    }
  }
}
