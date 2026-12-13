import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { switchMap, timer } from 'rxjs';
import { CONFIG } from '../../core/config';
import { CentralService } from '../../core/central.service';
import { CentralSettings, CentralView } from '../../core/models';
import { errorMessage } from '../../core/errors';

/** Production & Reserve Central: ver e alterar os parâmetros em tempo de execução. */
@Component({
  selector: 'app-central-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './central-page.html',
})
export class CentralPage {
  private readonly api = inject(CentralService);
  private readonly fb = inject(FormBuilder);

  readonly view = signal<CentralView | null>(null);
  readonly error = signal<string | null>(null);
  readonly message = signal<string | null>(null);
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
    timer(0, CONFIG.refreshMs).pipe(switchMap(() => this.api.get()), takeUntilDestroyed()).subscribe({
      next: v => {
        this.view.set(v);
        this.error.set(null);
        if (!this.loaded) {             // preenche o formulário só na 1.ª vez (não apagar o que se está a escrever)
          this.form.setValue(v.settings);
          this.loaded = true;
        }
      },
      error: err => this.error.set(errorMessage(err)),
    });
  }

  save(): void {
    this.api.update(this.form.getRawValue() as CentralSettings).subscribe({
      next: v => {
        this.view.set(v);
        this.message.set(`Guardado — disponível agora: ${v.availableKwh} kWh`);
        setTimeout(() => this.message.set(null), 3000);
      },
      error: err => this.error.set(errorMessage(err)),
    });
  }

  /** Atalho para a demonstração 9: quase sem reserva → insuficiência. */
  presetInsufficiency(): void {
    this.form.patchValue({ currentProductionKw: 1, storedKwh: 10, minReserveKwh: 10, supplyLimitKw: 1 });
  }

  presetDefault(): void {
    this.form.setValue({ capacityKw: 10, currentProductionKw: 5, storageCapacityKwh: 50, storedKwh: 30,
      minReserveKwh: 10, supplyLimitKw: 8 });
  }
}
