import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { EMPTY, catchError, switchMap, timer } from 'rxjs';
import { DecimalPipe } from '@angular/common';
import { Icon } from '../../shared/icon';
import { ToastService } from '../../shared/toast.service';
import { CONFIG } from '../../core/config';
import { CentralService } from '../../core/central.service';
import { CentralSettings, CentralView } from '../../core/models';
import { errorMessage } from '../../core/errors';

/** Production & Reserve Central: ver e alterar os parâmetros em tempo de execução. */
@Component({
  selector: 'app-central-page',
  imports: [ReactiveFormsModule, RouterLink, DecimalPipe, Icon],
  templateUrl: './central-page.html',
  styleUrl: './central-page.css',
})
export class CentralPage {
  private readonly api = inject(CentralService);
  private readonly fb = inject(FormBuilder);
  private readonly toasts = inject(ToastService);

  readonly view = signal<CentralView | null>(null);
  readonly error = signal<string | null>(null);
  private loaded = false;

  readonly form = this.fb.nonNullable.group({
    capacityKw: [0, [Validators.required, Validators.min(0)]],
    currentProductionKw: [0, [Validators.required, Validators.min(0)]],
    storageCapacityKwh: [0, [Validators.required, Validators.min(0)]],
    storedKwh: [0, [Validators.required, Validators.min(0)]],
    minReserveKwh: [0, [Validators.required, Validators.min(0)]],
    supplyLimitKw: [0, [Validators.required, Validators.min(0)]],
  });

  constructor() {
    // catchError DENTRO do switchMap: uma falha não termina o polling (volta a tentar daqui a 2 s).
    timer(0, CONFIG.refreshMs).pipe(
      switchMap(() => this.api.get().pipe(catchError(err => { this.error.set(errorMessage(err)); return EMPTY; }))),
      takeUntilDestroyed(),
    ).subscribe({
      next: v => {
        this.view.set(v);
        this.error.set(null);
        if (!this.loaded) {             // preenche o formulário só na 1.ª vez (não apagar o que se está a escrever)
          this.form.setValue(v.settings);
          this.loaded = true;
        }
      },
    });
  }

  save(): void {
    this.api.update(this.form.getRawValue() as CentralSettings).subscribe({
      next: v => {
        this.view.set(v);
        this.form.markAsPristine();
        this.toasts.ok(`Parâmetros guardados. Disponível agora: ${v.availableKwh} kWh`);
      },
      error: err => this.toasts.error(errorMessage(err)),
    });
  }

  /** Atalho para a demonstração 9: quase sem reserva → insuficiência. */
  presetInsufficiency(): void {
    this.form.patchValue({ currentProductionKw: 1, storedKwh: 10, minReserveKwh: 10, supplyLimitKw: 1 });
    this.form.markAsDirty();
  }

  presetDefault(): void {
    this.form.setValue({ capacityKw: 10, currentProductionKw: 5, storageCapacityKwh: 50, storedKwh: 30,
      minReserveKwh: 10, supplyLimitKw: 8 });
    this.form.markAsDirty();
  }

  pct(part: number, total: number): number {
    return total > 0 ? Math.round(Math.min(100, (part / total) * 100)) : 0;
  }
}
