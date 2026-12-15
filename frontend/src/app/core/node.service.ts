import { Injectable, inject } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import {
  Device, DeviceRequest, DeviceStatus, EnergyBalance, LedgerView, NodeIdentity, Simulation, StepResult,
} from './models';

/**
 * Acesso a UM Consumer Node. O endereço (baseUrl) não é fixo: vem do Coordinator,
 * que o conhece pelos heartbeats que cada nó publica no Kafka (descoberta dinâmica).
 */
@Injectable({ providedIn: 'root' })
export class NodeService {
  private readonly http = inject(HttpClient);

  identity(baseUrl: string): Observable<NodeIdentity> {
    return this.http.get<NodeIdentity>(`${baseUrl}/api/node`);
  }
  devices(baseUrl: string): Observable<Device[]> {
    return this.http.get<Device[]>(`${baseUrl}/api/devices`);
  }
  createDevice(baseUrl: string, body: Partial<DeviceRequest>): Observable<Device> {
    return this.http.post<Device>(`${baseUrl}/api/devices`, body);
  }
  updateDevice(baseUrl: string, id: number, body: Partial<DeviceRequest>): Observable<Device> {
    return this.http.put<Device>(`${baseUrl}/api/devices/${id}`, body);
  }
  changeStatus(baseUrl: string, id: number, status: DeviceStatus): Observable<Device> {
    return this.http.patch<Device>(`${baseUrl}/api/devices/${id}/status?value=${status}`, {});
  }
  deleteDevice(baseUrl: string, id: number): Observable<void> {
    return this.http.delete<void>(`${baseUrl}/api/devices/${id}`);
  }
  balance(baseUrl: string): Observable<EnergyBalance> {
    return this.http.get<EnergyBalance>(`${baseUrl}/api/balance`);
  }
  ledger(baseUrl: string): Observable<LedgerView> {
    return this.http.get<LedgerView>(`${baseUrl}/api/allocations`);
  }
  simulation(baseUrl: string): Observable<Simulation> {
    return this.http.get<Simulation>(`${baseUrl}/api/simulation`);
  }
  setHour(baseUrl: string, hour: number): Observable<EnergyBalance> {
    return this.http.put<EnergyBalance>(`${baseUrl}/api/simulation/hour?value=${hour}`, {});
  }
  resetHour(baseUrl: string): Observable<EnergyBalance> {
    return this.http.delete<EnergyBalance>(`${baseUrl}/api/simulation/hour`);
  }
  /** Faz passar 1 hora: as baterias carregam/descarregam de facto e a hora simulada avança. */
  advanceHour(baseUrl: string): Observable<StepResult> {
    return this.http.post<StepResult>(`${baseUrl}/api/simulation/advance`, {});
  }
}
