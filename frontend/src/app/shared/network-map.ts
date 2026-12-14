import { Component, computed, inject, input } from '@angular/core';
import { DecimalPipe } from '@angular/common';
import { Router } from '@angular/router';
import { AllocationView, NetworkNode } from '../core/models';

interface PlacedNode { node: NetworkNode; x: number; y: number; state: 'surplus' | 'deficit' | 'balanced' | 'down'; }
interface Edge { a: AllocationView; d: string; lx: number; ly: number; }

const W = 860, H = 440, CX = W / 2, CY = H / 2, R = 36;

/**
 * Mapa vivo da rede: Consumer Nodes à volta da Central, setas = alocações da ronda actual.
 * Desenhado em SVG puro (sem bibliotecas). Clicar num nó abre a sua página.
 */
@Component({
  selector: 'app-network-map',
  imports: [DecimalPipe],
  template: `
  <svg [attr.viewBox]="'0 0 ' + W + ' ' + H" class="map" role="img"
       aria-label="Mapa da rede: nós, central e fluxos de energia da ronda actual">
    <defs>
      @for (k of ['ok', 'pending', 'rejected']; track k) {
        <marker [attr.id]="'arrow-' + k" viewBox="0 0 10 10" refX="9" refY="5" markerWidth="7" markerHeight="7" orient="auto-start-reverse">
          <path d="M0 0 10 5 0 10z" [attr.class]="'arrowhead ' + k" />
        </marker>
      }
    </defs>

    <!-- ligações físicas (todos os nós estão ligados à rede da comunidade) -->
    @for (p of placed(); track p.node.id) {
      <line [attr.x1]="CX" [attr.y1]="CY" [attr.x2]="p.x" [attr.y2]="p.y" class="wire" />
    }

    <!-- fluxos de energia desta ronda -->
    @for (e of edges(); track e.a.allocationId) {
      <path [attr.d]="e.d" class="flow" [class.pending]="e.a.status === 'PROPOSED'" [class.rejected]="e.a.status === 'REJECTED'"
            [attr.marker-end]="'url(#arrow-' + (e.a.status === 'CONFIRMED' ? 'ok' : e.a.status === 'PROPOSED' ? 'pending' : 'rejected') + ')'" />
      <g [attr.transform]="'translate(' + e.lx + ',' + e.ly + ')'">
        <rect x="-26" y="-11" width="52" height="22" rx="11" class="flow-label-bg" />
        <text class="flow-label" text-anchor="middle" dy="4">{{ e.a.kwh | number: '1.0-2' }} kWh</text>
      </g>
    }

    <!-- Central (subestação) -->
    <g [attr.transform]="'translate(' + CX + ',' + CY + ')'" class="central" [class.down]="!central()?.available"
       (click)="open('/central')" tabindex="0" (keydown.enter)="open('/central')">
      <rect x="-48" y="-30" width="96" height="60" rx="8" />
      <text text-anchor="middle" y="-6" class="central-name">Central</text>
      <text text-anchor="middle" y="14" class="central-value">
        {{ central()?.available ? ((central()?.surplusKwh ?? 0) | number: '1.0-2') + ' kWh' : 'indisponível' }}</text>
    </g>

    <!-- Consumer Nodes -->
    @for (p of placed(); track p.node.id) {
      <g [attr.transform]="'translate(' + p.x + ',' + p.y + ')'" class="node" [attr.data-state]="p.state"
         (click)="open('/nodes/' + p.node.id)" tabindex="0" (keydown.enter)="open('/nodes/' + p.node.id)">
        <circle [attr.r]="R" />
        <text text-anchor="middle" dy="5" class="node-value">
          @switch (p.state) {
            @case ('surplus') { +{{ p.node.surplusKwh | number: '1.0-1' }} }
            @case ('deficit') { −{{ p.node.deficitKwh | number: '1.0-1' }} }
            @case ('down') { off }
            @default { 0 }
          }
        </text>
        <text text-anchor="middle" [attr.y]="R + 18" class="node-name">{{ p.node.name }}</text>
        <text text-anchor="middle" [attr.y]="R + 33" class="node-id">{{ p.node.id }}</text>
      </g>
    }

    @if (!placed().length) {
      <text [attr.x]="CX" [attr.y]="CY + 70" text-anchor="middle" class="empty">
        Nenhum nó ligado. Arranque um Consumer Node para o ver aqui.</text>
    }
  </svg>
  <ul class="legend" aria-label="Legenda do mapa">
    <li><span class="dot surplus"></span>Com excedente (+kWh)</li>
    <li><span class="dot deficit"></span>Em défice (−kWh)</li>
    <li><span class="dot balanced"></span>Equilibrado</li>
    <li><span class="dot down"></span>Indisponível</li>
    <li><span class="line ok"></span>Alocação confirmada</li>
    <li><span class="line pending"></span>Proposta</li>
  </ul>
  `,
  styles: [`
    :host { display: block; }
    .map { width: 100%; height: auto; display: block; }
    .wire { stroke: var(--line); stroke-width: 1.5; }
    .flow { fill: none; stroke: var(--surplus); stroke-width: 2.5; stroke-dasharray: 7 6; animation: flow 1.1s linear infinite; }
    .flow.pending { stroke: var(--pending); }
    .flow.rejected { stroke: var(--deficit); opacity: .45; animation: none; }
    .arrowhead.ok { fill: var(--surplus); } .arrowhead.pending { fill: var(--pending); } .arrowhead.rejected { fill: var(--deficit); }
    .flow-label-bg { fill: var(--surface); stroke: var(--line); }
    .flow-label { font-size: 11px; font-weight: 600; fill: var(--ink); font-variant-numeric: tabular-nums; }
    @keyframes flow { to { stroke-dashoffset: -26; } }
    @media (prefers-reduced-motion: reduce) { .flow { animation: none; } }

    .central { cursor: pointer; }
    .central rect { fill: var(--central); }
    .central.down rect { fill: var(--muted); }
    .central-name { fill: #fff; font-size: 13px; font-weight: 700; }
    .central-value { fill: #DCE6F5; font-size: 12px; font-variant-numeric: tabular-nums; }

    .node { cursor: pointer; }
    .node circle { fill: var(--surface); stroke-width: 3; stroke: var(--balanced); }
    .node[data-state='surplus'] circle { stroke: var(--surplus); fill: var(--surplus-soft); }
    .node[data-state='deficit'] circle { stroke: var(--deficit); fill: var(--deficit-soft); }
    .node[data-state='down'] circle { stroke: var(--muted); stroke-dasharray: 4 4; fill: var(--bg); }
    .node:hover circle, .node:focus circle { stroke-width: 4.5; }
    .node:focus, .central:focus { outline: none; }
    .node-value { font-size: 15px; font-weight: 700; fill: var(--ink); font-variant-numeric: tabular-nums; }
    .node[data-state='down'] .node-value { fill: var(--muted); font-weight: 500; }
    .node-name { font-size: 13px; font-weight: 600; fill: var(--ink); }
    .node-id { font-size: 11px; fill: var(--muted); }
    .empty { fill: var(--muted); font-size: 14px; }

    .legend { list-style: none; display: flex; flex-wrap: wrap; gap: 6px 18px; margin: 4px 0 0; padding: 0; font-size: 12.5px; color: var(--ink-2); }
    .legend li { display: inline-flex; align-items: center; gap: 7px; }
    .dot { width: 11px; height: 11px; border-radius: 50%; border: 2.5px solid; background: var(--surface); }
    .dot.surplus { border-color: var(--surplus); } .dot.deficit { border-color: var(--deficit); }
    .dot.balanced { border-color: var(--balanced); } .dot.down { border-color: var(--muted); border-style: dashed; }
    .line { width: 22px; border-top: 2.5px dashed; } .line.ok { border-color: var(--surplus); } .line.pending { border-color: var(--pending); }
  `],
})
export class NetworkMap {
  private readonly router = inject(Router);

  readonly nodes = input.required<NetworkNode[]>();
  readonly central = input<NetworkNode | null>(null);
  readonly allocations = input<AllocationView[]>([]);

  protected readonly W = W; protected readonly H = H; protected readonly CX = CX; protected readonly CY = CY; protected readonly R = R;

  /** Posição de cada nó numa elipse à volta da Central (ordem estável pelo id). */
  readonly placed = computed<PlacedNode[]>(() => {
    const list = [...this.nodes()].sort((a, b) => a.id.localeCompare(b.id));
    const n = list.length;
    return list.map((node, i) => {
      const angle = -Math.PI / 2 + (2 * Math.PI * i) / Math.max(n, 1);
      const state: PlacedNode['state'] = !node.available ? 'down'
        : node.surplusKwh > 0 ? 'surplus' : node.deficitKwh > 0 ? 'deficit' : 'balanced';
      return { node, x: CX + Math.cos(angle) * 330, y: CY + Math.sin(angle) * 158, state };
    });
  });

  /** Cada alocação vira uma curva do fornecedor para o consumidor, encurtada até à borda dos círculos. */
  readonly edges = computed<Edge[]>(() => {
    const pos = new Map<string, { x: number; y: number; r: number }>();
    for (const p of this.placed()) pos.set(p.node.id, { x: p.x, y: p.y, r: R + 4 });
    const c = this.central();
    if (c) pos.set(c.id, { x: CX, y: CY, r: 52 });
    const result: Edge[] = [];
    for (const a of this.allocations()) {
      const from = pos.get(a.providerId), to = pos.get(a.consumerId);
      if (!from || !to) continue;
      const dx = to.x - from.x, dy = to.y - from.y, len = Math.hypot(dx, dy) || 1;
      const ux = dx / len, uy = dy / len;
      const x1 = from.x + ux * from.r, y1 = from.y + uy * from.r;
      const x2 = to.x - ux * to.r, y2 = to.y - uy * to.r;
      const bend = 36;                                   // curva para separar fluxos opostos
      const mx = (x1 + x2) / 2 - uy * bend, my = (y1 + y2) / 2 + ux * bend;
      result.push({ a, d: `M${x1},${y1} Q${mx},${my} ${x2},${y2}`, lx: (x1 + 2 * mx + x2) / 4, ly: (y1 + 2 * my + y2) / 4 });
    }
    return result;
  });

  open(path: string): void {
    this.router.navigateByUrl(path);
  }
}
