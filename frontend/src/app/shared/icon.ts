import { Component, input } from '@angular/core';

/**
 * Ícones SVG próprios (traço 1.8, 24×24). Sem fontes nem CDNs externos:
 * a interface funciona mesmo sem internet (ex.: no dia da defesa).
 */
const PATHS: Record<string, string> = {
  bolt: 'M13 2 4 14h7l-1 8 9-12h-7l1-8z',
  grid: 'M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z',
  home: 'M3 11 12 4l9 7M5 10v10h14V10M10 20v-6h4v6',
  factory: 'M3 21V10l6 4v-4l6 4V6h3l1 15H3zM7 17h2M12 17h2',
  sun: 'M12 7a5 5 0 1 0 0 10 5 5 0 0 0 0-10zM12 1v3M12 20v3M4.2 4.2l2.1 2.1M17.7 17.7l2.1 2.1M1 12h3M20 12h3M4.2 19.8l2.1-2.1M17.7 6.3l2.1-2.1',
  plug: 'M9 2v5M15 2v5M6 7h12v4a6 6 0 0 1-12 0V7zM12 17v5',
  battery: 'M3 8h15v8H3zM21 11v2M6 11v2',
  crown: 'M3 18h18M4 8l4 4 4-7 4 7 4-4-2 10H6L4 8z',
  alert: 'M12 3 2 20h20L12 3zM12 10v4M12 17h.01',
  check: 'M4 12l5 5L20 6',
  refresh: 'M20 11a8 8 0 0 0-14.9-3M4 4v4h4M4 13a8 8 0 0 0 14.9 3M20 20v-4h-4',
  plus: 'M12 5v14M5 12h14',
  power: 'M12 3v8M6.3 6.3a8 8 0 1 0 11.4 0',
  trash: 'M4 7h16M9 7V4h6v3M6 7l1 13h10l1-13',
  edit: 'M4 20h4L19 9l-4-4L4 16v4z',
  clock: 'M12 7v5l3 2M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z',
  back: 'M15 5l-7 7 7 7',
  link: 'M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1',
  sliders: 'M4 6h10M18 6h2M4 12h4M12 12h8M4 18h12M20 18h0M14 4v4M8 10v4M16 16v4',
  undo: 'M9 14 4 9l5-5M4 9h11a5 5 0 0 1 0 10h-3',
};

@Component({
  selector: 'app-icon',
  template: `<svg [attr.width]="size()" [attr.height]="size()" viewBox="0 0 24 24" fill="none"
      stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
      <path [attr.d]="path()" /></svg>`,
  styles: [':host { display: inline-flex; vertical-align: middle; }'],
})
export class Icon {
  readonly name = input.required<string>();
  readonly size = input(18);
  protected path(): string {
    return PATHS[this.name()] ?? '';
  }
}
