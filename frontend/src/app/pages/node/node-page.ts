import { Component, inject, input, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { DecimalPipe } from '@angular/common';
import { Icon } from '../../shared/icon';
import { ToastService } from '../../shared/toast.service';
import { EMPTY, catchError, combineLatest, forkJoin, map, of, switchMap, timer } from 'rxjs';
import { CONFIG } from '../../core/config';
import { CoordinatorService } from '../../core/coordinator.service';
import { NodeService } from '../../core/node.service';
import { Device, DeviceRequest, DeviceStatus, DeviceType, EnergyBalance, LedgerView, Simulation } from '../../core/models';
import { errorMessage } from '../../core/errors';

/**
 * Página de UM Consumer Node (rota /nodes/:id).
 * 1. Pergunta ao Coordinator qual é o URL do nó com este id (descoberta dinâmica).
 * 2. Fala DIRECTAMENTE com esse nó para gerir dispositivos e ver o balanço.
 */
@Component({
  selector: 'app-node-page',
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe, Icon],
  templateUrl: './node-page.html',
  styleUrl: './node-page.css',
})
export class NodePage {
  private readonly coordinator = inject(CoordinatorService);
  private readonly nodeApi = inject(NodeService);
  private readonly fb = inject(FormBuilder);
  private readonly toasts = inject(ToastService);

  /** Parâmetro da rota (/nodes/:id), recebido como input graças a withComponentInputBinding(). */
  readonly id = input.required<string>();

  readonly baseUrl = signal<string | null>(null);
  readonly nodeName = signal<string>('');
  readonly available = signal<boolean>(true);
  readonly devices = signal<Device[]>([]);
  readonly balance = signal<EnergyBalance | null>(null);
  readonly ledger = signal<LedgerView | null>(null);
  readonly simulation = signal<Simulation | null>(null);
  readonly error = signal<string | null>(null);
  readonly editingId = signal<number | null>(null);

  /** Formulário reactivo: os campos de cada tipo só são enviados se o tipo for esse. */
  readonly form = this.fb.group({
    name: ['', Validators.required],
    type: ['CONSUMPTION' as DeviceType, Validators.required],
    status: ['ACTIVE' as DeviceStatus],
    powerKw: [null as number | null], priority: [3 as number | null],
    startHour: [0 as number | null], endHour: [24 as number | null], dutyCycle: [1 as number | null],
    capacityKw: [null as number | null], currentProductionKw: [null as number | null],
    capacityKwh: [null as number | null], storedKwh: [null as number | null], minReserveKwh: [0 as number | null],
    maxChargeKw: [null as number | null], maxDischargeKw: [null as number | null],
  });
  readonly selectedType = signal<DeviceType>('CONSUMPTION');
  hourInput: number | null = null;

  private static readonly FIELDS: Record<DeviceType, (keyof DeviceRequest)[]> = {
    CONSUMPTION: ['powerKw', 'priority', 'startHour', 'endHour', 'dutyCycle'],
    PRODUCTION: ['capacityKw', 'currentProductionKw'],
    STORAGE: ['capacityKwh', 'storedKwh', 'minReserveKwh', 'maxChargeKw', 'maxDischargeKw'],
  };

  constructor() {
    this.form.controls.type.valueChanges.pipe(takeUntilDestroyed())
      .subscribe(t => this.selectedType.set(t ?? 'CONSUMPTION'));

    // Sempre que o id da rota muda (ou a cada 2 s): descobre o URL do nó e carrega tudo.
    combineLatest([toObservable(this.id), timer(0, CONFIG.refreshMs)]).pipe(
      switchMap(([id]) => this.coordinator.network().pipe(
        map(nodes => nodes.find(n => n.id === id) ?? null),
        catchError(() => of(null)))),
      switchMap(node => {
        if (!node?.url) {
          this.error.set('Nó desconhecido ou sem endereço (está a correr?)');
          return EMPTY;
        }
        this.baseUrl.set(node.url);
        this.nodeName.set(node.name);
        this.available.set(node.available);
        return forkJoin({
          devices: this.nodeApi.devices(node.url),
          balance: this.nodeApi.balance(node.url),
          ledger: this.nodeApi.ledger(node.url),
          simulation: this.nodeApi.simulation(node.url),
        }).pipe(catchError(err => { this.error.set(errorMessage(err)); return EMPTY; }));
      }),
      takeUntilDestroyed(),
    ).subscribe(data => {
      this.devices.set(data.devices);
      this.balance.set(data.balance);
      this.ledger.set(data.ledger);
      this.simulation.set(data.simulation);
      this.error.set(null);
    });
  }

  // ---------- acções ----------

  save(): void {
    const url = this.baseUrl();
    if (!url || this.form.invalid) return;
    const v = this.form.getRawValue();
    const type = v.type as DeviceType;
    const body: Partial<DeviceRequest> = { name: v.name!, type, status: v.status as DeviceStatus };
    for (const f of NodePage.FIELDS[type]) {
      const value = v[f as keyof typeof v];
      if (value !== null && value !== undefined && value !== '') {
        (body as Record<string, unknown>)[f] = Number(value);
      }
    }
    const id = this.editingId();
    const call = id === null ? this.nodeApi.createDevice(url, body) : this.nodeApi.updateDevice(url, id, body);
    call.subscribe({
      next: () => { this.toasts.ok(id === null ? `"${body.name}" adicionado` : `"${body.name}" actualizado`); this.resetForm(); },
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  edit(d: Device): void {
    this.editingId.set(d.id);
    this.form.reset({ ...d });
    this.form.controls.type.disable();          // o tipo não pode mudar (regra do backend)
    this.selectedType.set(d.type);
  }

  resetForm(): void {
    this.editingId.set(null);
    this.form.controls.type.enable();
    this.form.reset({ name: '', type: 'CONSUMPTION', status: 'ACTIVE', priority: 3, startHour: 0, endHour: 24,
      dutyCycle: 1, minReserveKwh: 0 });
    this.selectedType.set('CONSUMPTION');
  }

  toggle(d: Device): void {
    const url = this.baseUrl();
    if (!url) return;
    const next: DeviceStatus = d.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE';
    this.nodeApi.changeStatus(url, d.id, next).subscribe({
      next: () => this.toasts.ok(`"${d.name}" ${next === 'ACTIVE' ? 'activado' : 'desactivado'}`),
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  remove(d: Device): void {
    const url = this.baseUrl();
    if (!url || !confirm(`Remover "${d.name}"?`)) return;
    this.nodeApi.deleteDevice(url, d.id).subscribe({
      next: () => { this.toasts.ok(`"${d.name}" removido`); if (this.editingId() === d.id) this.resetForm(); },
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  setHour(): void {
    const url = this.baseUrl();
    if (!url || this.hourInput === null) return;
    const hour = this.hourInput;
    this.nodeApi.setHour(url, hour).subscribe({
      next: () => this.toasts.ok(`Hora simulada: ${hour}h`),
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  resetHour(): void {
    const url = this.baseUrl();
    if (url) this.nodeApi.resetHour(url).subscribe({
      next: () => this.toasts.ok('A usar a hora real'),
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  // ---------- apresentação ----------

  describe(d: Device): string {
    if (d.type === 'CONSUMPTION') {
      const uso = d.dutyCycle !== null && d.dutyCycle < 1 ? `, uso ${Math.round(d.dutyCycle * 100)}%` : '';
      return `${d.powerKw} kW, prioridade ${d.priority}, ${d.startHour}h–${d.endHour}h${uso}`;
    }
    if (d.type === 'PRODUCTION') return `${d.currentProductionKw} / ${d.capacityKw} kW`;
    return `${d.storedKwh} / ${d.capacityKwh} kWh, reserva ${d.minReserveKwh}, carga ${d.maxChargeKw} kW, descarga ${d.maxDischargeKw} kW`;
  }

  typeLabel(t: DeviceType): string {
    return t === 'CONSUMPTION' ? 'Consumo' : t === 'PRODUCTION' ? 'Produção' : 'Armazenamento';
  }

  statusLabel(s: DeviceStatus): string {
    return s === 'ACTIVE' ? 'Activo' : s === 'INACTIVE' ? 'Inactivo' : 'Indisponível';
  }

  stillMissing(): number {
    const b = this.balance(), l = this.ledger();
    if (!b || !l) return 0;
    return Math.max(0, Math.round((b.deficitKwh - l.receivedKwh) * 1000) / 1000);
  }

  /** "Avançar 1 hora": aplica às baterias a carga/descarga do intervalo e avança a hora. */
  advanceHour(): void {
    const url = this.baseUrl();
    if (!url) return;
    this.nodeApi.advanceHour(url).subscribe({
      next: r => {
        const fmt = (v: number) => v.toFixed(2).replace(/\.?0+$/, '');
        const battery = r.movedKwh === 0 ? 'baterias sem alteração'
          : `baterias ${fmt(r.storedBeforeKwh)} → ${fmt(r.storedAfterKwh)} kWh`;
        this.toasts.ok(`Passou 1 hora (${r.fromHour}h → ${r.toHour}h): ${battery}`);
      },
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  typeIcon(t: DeviceType): string {
    return t === 'CONSUMPTION' ? 'plug' : t === 'PRODUCTION' ? 'sun' : 'battery';
  }

  /** Percentagem de carga da bateria (0–100) para a barra de nível. */
  batteryPct(stored: number, capacity: number): number {
    return capacity > 0 ? Math.round(Math.min(100, (stored / capacity) * 100)) : 0;
  }

  nameOf(id: string): string {
    return this.coordinator.lastNetwork().find(n => n.id === id)?.name ?? id;
  }
}
