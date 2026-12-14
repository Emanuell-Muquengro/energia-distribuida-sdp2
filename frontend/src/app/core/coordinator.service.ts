import { Injectable, inject, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, catchError, forkJoin, map, of, switchMap, tap, throwError } from 'rxjs';
import { CONFIG } from './config';
import { LeaderView, NetworkNode, RoundView } from './models';

/**
 * Acesso ao Coordinator, com FAILOVER no lado do cliente:
 * pergunta /api/leader a todos os Coordinators configurados e usa o que for líder.
 */
@Injectable({ providedIn: 'root' })
export class CoordinatorService {
  private readonly http = inject(HttpClient);

  /** URL do Coordinator líder actual (null = nenhum encontrado). */
  readonly leaderUrl = signal<string | null>(null);
  readonly leaderView = signal<LeaderView | null>(null);
  /** Última lista de participantes recebida (para mostrar nomes em vez de ids). */
  readonly lastNetwork = signal<NetworkNode[]>([]);

  /** Descobre o líder: o primeiro Coordinator que responder com leader=true. */
  private findLeader(): Observable<string> {
    const probes = CONFIG.coordinators.map(url =>
      this.http.get<LeaderView>(`${url}/api/leader`).pipe(
        map(view => ({ url, view })),
        catchError(() => of(null)),              // Coordinator em baixo → ignorar
      ));
    return forkJoin(probes).pipe(
      switchMap(results => {
        const found = results.find(r => r?.view.leader) ?? results.find(r => r !== null);
        if (!found) {
          this.leaderUrl.set(null);
          return throwError(() => new Error('Nenhum Coordinator disponível'));
        }
        this.leaderUrl.set(found.url);
        this.leaderView.set(found.view);
        return of(found.url);
      }));
  }

  /** Executa um pedido no líder actual; se falhar, volta a procurar o líder (failover). */
  private onLeader<T>(request: (url: string) => Observable<T>): Observable<T> {
    const current = this.leaderUrl();
    const viaLeader = (url: string) => request(url);
    if (!current) {
      return this.findLeader().pipe(switchMap(viaLeader));
    }
    return request(current).pipe(
      catchError(() => this.findLeader().pipe(switchMap(viaLeader))));
  }

  /** Pergunta /api/leader a TODAS as instâncias (página Coordinators). null = não respondeu. */
  probeAll(): Observable<{ url: string; view: LeaderView | null }[]> {
    return forkJoin(CONFIG.coordinators.map(url =>
      this.http.get<LeaderView>(`${url}/api/leader`).pipe(
        map(view => ({ url, view: view as LeaderView | null })),
        catchError(() => of({ url, view: null })))));
  }

  refreshLeader(): Observable<string> {
    return this.findLeader();
  }

  network(): Observable<NetworkNode[]> {
    return this.onLeader(url => this.http.get<NetworkNode[]>(`${url}/api/network`)).pipe(
      tap(nodes => this.lastNetwork.set(nodes)));
  }

  /** null quando ainda não houve nenhuma ronda (404). */
  currentRound(): Observable<RoundView | null> {
    return this.onLeader(url => this.http.get<RoundView>(`${url}/api/rounds/current`).pipe(
      catchError(err => err.status === 404 ? of(null) : throwError(() => err))));
  }

  forceRound(): Observable<RoundView> {
    return this.onLeader(url => this.http.post<RoundView>(`${url}/api/rounds`, {}));
  }
}
