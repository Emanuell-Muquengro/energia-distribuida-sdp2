import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { CONFIG } from './config';
import { CentralSettings, CentralView } from './models';

@Injectable({ providedIn: 'root' })
export class CentralService {
  private readonly http = inject(HttpClient);

  get(): Observable<CentralView> {
    return this.http.get<CentralView>(`${CONFIG.central}/api/central`);
  }
  update(settings: CentralSettings): Observable<CentralView> {
    return this.http.put<CentralView>(`${CONFIG.central}/api/central`, settings);
  }
}
