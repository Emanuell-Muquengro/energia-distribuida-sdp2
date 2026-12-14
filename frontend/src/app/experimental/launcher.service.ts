import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CONFIG } from '../core/config';

export interface LaunchedNode {
  id: string; name: string; port: number; pid: number; alive: boolean; startedAt: string; url: string;
}
export interface LaunchRequest { id: string; name: string; port: number; seedExample: boolean; }

/** EXPERIMENTAL: fala com o Node Launcher (arranca/pára processos de Consumer Nodes). */
@Injectable({ providedIn: 'root' })
export class LauncherService {
  private readonly http = inject(HttpClient);

  list(): Observable<LaunchedNode[]> {
    return this.http.get<LaunchedNode[]>(`${CONFIG.launcher}/api/launched`);
  }
  launch(req: LaunchRequest): Observable<LaunchedNode> {
    return this.http.post<LaunchedNode>(`${CONFIG.launcher}/api/launched`, req);
  }
  stop(id: string): Observable<void> {
    return this.http.delete<void>(`${CONFIG.launcher}/api/launched/${id}`);
  }
}
