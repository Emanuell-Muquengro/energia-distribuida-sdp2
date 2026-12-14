import { Component, inject } from '@angular/core';
import { DatePipe, DecimalPipe } from '@angular/common';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { NetworkStore } from './core/network.store';
import { ToastService } from './shared/toast.service';
import { Icon } from './shared/icon';

/**
 * Componente raiz: barra lateral (navegação + nós em tempo real), área das páginas e notificações.
 * Arranca o NetworkStore, que mantém o estado da rede actualizado para toda a aplicação.
 */
@Component({
  selector: 'app-root',
  imports: [RouterOutlet, RouterLink, RouterLinkActive, DatePipe, DecimalPipe, Icon],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class App {
  protected readonly store = inject(NetworkStore);
  protected readonly toasts = inject(ToastService);

  constructor() {
    this.store.start();
  }
}
