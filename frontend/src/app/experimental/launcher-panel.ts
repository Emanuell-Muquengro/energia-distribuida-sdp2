import { Component, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { catchError, of, switchMap, timer } from 'rxjs';
import { LaunchedNode, LauncherService } from './launcher.service';
import { errorMessage } from '../core/errors';

/**
 * EXPERIMENTAL — painel para criar/parar Consumer Nodes a partir da interface.
 * Só aparece se o Launcher (porta 8070) estiver a correr; caso contrário fica invisível.
 * Para remover a experiência: apagar a pasta experimental/ e a tag <app-launcher-panel> do dashboard.
 */
@Component({
  selector: 'app-launcher-panel',
  imports: [ReactiveFormsModule],
  template: `
    @if (available()) {
      <section>
        <h2>Gestão de nós <span class="pill PROPOSED">experimental</span></h2>
        <form class="panel" [formGroup]="form" (ngSubmit)="launch()">
          <div class="row">
            <label>Id (ex.: node-d) <input formControlName="id" placeholder="node-d"></label>
            <label>Nome <input formControlName="name" placeholder="Escola"></label>
            <label>Porta <input type="number" formControlName="port"></label>
            <label class="check"><span>Dispositivos de exemplo</span>
              <input type="checkbox" formControlName="seedExample"></label>
          </div>
          <div class="row-buttons">
            <button class="primary" type="submit" [disabled]="form.invalid || busy()">
              {{ busy() ? 'A arrancar…' : 'Arrancar nó' }}</button>
            @if (message()) { <span class="green">{{ message() }}</span> }
            @if (error()) { <span class="red">{{ error() }}</span> }
          </div>
        </form>

        @if (launched().length) {
          <table>
            <thead><tr><th>Id</th><th>Nome</th><th>Porta</th><th>PID</th><th>Processo</th><th></th></tr></thead>
            <tbody>
              @for (n of launched(); track n.id) {
                <tr>
                  <td>{{ n.id }}</td><td>{{ n.name }}</td><td>{{ n.port }}</td><td class="muted">{{ n.pid }}</td>
                  <td><span class="pill" [class.ok]="n.alive" [class.bad]="!n.alive">{{ n.alive ? 'a correr' : 'terminou' }}</span></td>
                  <td class="actions"><button class="danger" (click)="stop(n)">Parar</button></td>
                </tr>
              }
            </tbody>
          </table>
        }
        <p class="muted small">O nó é um processo novo e independente; aparece na tabela de participantes
          quando o Coordinator receber o primeiro heartbeat (~10–20 s, tempo de arranque do Spring).</p>
      </section>
    }
  `,
  styles: [`.check { align-content: start; } .check input { width: auto; justify-self: start; }`],
})
export class LauncherPanel {
  private readonly api = inject(LauncherService);
  private readonly fb = inject(FormBuilder);

  readonly available = signal(false);
  readonly launched = signal<LaunchedNode[]>([]);
  readonly busy = signal(false);
  readonly message = signal<string | null>(null);
  readonly error = signal<string | null>(null);

  readonly form = this.fb.nonNullable.group({
    id: ['', [Validators.required, Validators.pattern('[a-z0-9-]{1,30}')]],
    name: ['', [Validators.required, Validators.maxLength(40)]],
    port: [8086, [Validators.required, Validators.min(1024), Validators.max(65535)]],
    seedExample: [false],
  });

  constructor() {
    timer(0, 3000).pipe(
      switchMap(() => this.api.list().pipe(catchError(() => of(null)))),   // Launcher em baixo → null
      takeUntilDestroyed(),
    ).subscribe(list => {
      this.available.set(list !== null);
      this.launched.set(list ?? []);
    });
  }

  launch(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.launch(this.form.getRawValue()).subscribe({
      next: n => {
        this.busy.set(false);
        this.message.set(`${n.id} arrancado (pid ${n.pid}) — vai aparecer nos participantes em breve`);
        setTimeout(() => this.message.set(null), 6000);
        this.form.patchValue({ id: '', name: '', port: n.port + 1, seedExample: false });
      },
      error: err => { this.busy.set(false); this.error.set(errorMessage(err)); },
    });
  }

  stop(n: LaunchedNode): void {
    if (!confirm(`Parar o nó ${n.id}? (fica indisponível no Coordinator)`)) return;
    this.api.stop(n.id).subscribe({ error: err => this.error.set(errorMessage(err)) });
  }
}
