import {
  Component,
  EventEmitter,
  Input,
  OnChanges,
  Output,
  SimpleChanges,
  computed,
  signal
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Discipline, GraphEdge, GraphNode, KnowledgeGraph } from '../../models/study.models';

interface PositionedNode extends GraphNode {
  x: number;
  y: number;
  r: number;
}

/**
 * Mapa de Conhecimento Interativo (Study Knowledge Graph) em SVG + Layout de Forca deterministico.
 * Zero dependencias pesadas externas, 100% responsivo e com painel lateral acessivel por teclado.
 */
@Component({
  selector: 'app-knowledge-graph',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="graph-shell" aria-label="Mapa de Conhecimento de Estudos">
      <div class="graph-toolbar">
        <div>
          <h2 class="graph-title">Mapa de Conhecimento (Grafo)</h2>
          <p class="graph-sub">
            Visualize como suas disciplinas, resumos, tags e conceitos extraídos pela IA se conectam entre si.
          </p>
        </div>

        <div class="toolbar-controls">
          <label for="graph-disc-filter" class="sr-only">Filtrar grafo por disciplina</label>
          <select
            id="graph-disc-filter"
            class="select"
            [ngModel]="selectedDisciplineId ?? ''"
            (ngModelChange)="filterDiscipline.emit($event || null)">
            <option value="">Todas as disciplinas</option>
            @for (d of disciplines; track d.id) {
              <option [value]="d.id">{{ d.name }}</option>
            }
          </select>

          <button type="button" class="btn btn-secondary btn-sm" (click)="zoomIn()" aria-label="Aumentar zoom">+</button>
          <button type="button" class="btn btn-secondary btn-sm" (click)="zoomOut()" aria-label="Diminuir zoom">−</button>
          <button type="button" class="btn btn-ghost btn-sm" (click)="resetView()">Resetar</button>
          <button type="button" class="btn btn-ghost btn-sm" (click)="goHome.emit()">← Início</button>
        </div>
      </div>

      @if (graph) {
        <div class="stats-strip">
          <span><span class="legend-dot disc"></span> {{ graph.stats.disciplineCount }} Disciplinas</span>
          <span><span class="legend-dot sum"></span> {{ graph.stats.summaryCount }} Resumos</span>
          <span><span class="legend-dot concept"></span> {{ graph.stats.conceptCount }} Conceitos / Tags</span>
          <span><strong>{{ graph.stats.edgeCount }}</strong> Conexões semânticas</span>
        </div>
      }

      <div class="graph-grid">
        <div class="canvas-wrap">
          @if (positionedNodes().length === 0) {
            <div class="empty-graph">
              <p>Cadastre ou gere resumos com IA para construir automaticamente seu Grafo de Conhecimento.</p>
            </div>
          } @else {
            <svg
              class="graph-svg"
              [attr.viewBox]="viewBox()"
              role="img"
              aria-label="Grafo interativo conectando disciplinas, resumos e conceitos">
              <defs>
                <marker id="arrow" viewBox="0 0 10 10" refX="20" refY="5" markerWidth="6" markerHeight="6" orient="auto-start-reverse">
                  <path d="M 0 1 L 10 5 L 0 9 z" fill="#94a3b8"></path>
                </marker>
              </defs>

              <!-- Arestas -->
              @for (edge of resolvedEdges(); track edge.id) {
                <g [class.dimmed]="isEdgeDimmed(edge)">
                  <line
                    [attr.x1]="edge.x1"
                    [attr.y1]="edge.y1"
                    [attr.x2]="edge.x2"
                    [attr.y2]="edge.y2"
                    [attr.stroke]="edge.type === 'SEMANTIC' ? 'var(--warning)' : 'var(--graph-edge)'"
                    [attr.stroke-width]="edge.type === 'SEMANTIC' ? 2 : 1.3"
                    [attr.stroke-dasharray]="edge.type === 'SEMANTIC' ? '5 3' : null"
                    [attr.marker-end]="edge.type === 'SEMANTIC' ? 'url(#arrow)' : null">
                  </line>
                  @if (edge.type === 'SEMANTIC') {
                    <text
                      [attr.x]="(edge.x1 + edge.x2) / 2"
                      [attr.y]="(edge.y1 + edge.y2) / 2 - 4"
                      class="edge-label">
                      {{ edge.label }}
                    </text>
                  }
                </g>
              }

              <!-- Nos -->
              @for (node of positionedNodes(); track node.id) {
                <g
                  class="node-group"
                  [class.selected]="selectedNode()?.id === node.id"
                  [class.dimmed]="isNodeDimmed(node.id)"
                  tabindex="0"
                  role="button"
                  [attr.aria-label]="nodeTypeLabel(node.type) + ': ' + node.label"
                  (click)="selectNode(node)"
                  (keydown.enter)="selectNode(node)"
                  (keydown.space)="selectNode(node); $event.preventDefault()">
                  <circle
                    [attr.cx]="node.x"
                    [attr.cy]="node.y"
                    [attr.r]="node.r"
                    [attr.fill]="node.colorHex"
                    [attr.stroke]="selectedNode()?.id === node.id ? 'var(--text-primary)' : 'var(--bg-surface)'"
                    [attr.stroke-width]="selectedNode()?.id === node.id ? 3 : 2">
                  </circle>
                  <text
                    [attr.x]="node.x"
                    [attr.y]="node.y + node.r + 14"
                    class="node-label">
                    {{ truncate(node.label, 24) }}
                  </text>
                </g>
              }
            </svg>
          }
        </div>

        <!-- Painel lateral de detalhes e acoes (acessivel por teclado) -->
        <aside class="inspector-panel" aria-label="Detalhes do nó selecionado">
          @if (selectedNode(); as node) {
            <div class="inspector-content">
              <span class="type-pill" [style.background]="node.colorHex + '1a'" [style.color]="node.colorHex">
                {{ nodeTypeLabel(node.type) }}
              </span>
              <h3 class="inspector-title">{{ node.label }}</h3>
              <p class="inspector-sub">{{ node.subtitle }}</p>

              <div class="inspector-actions">
                @if (node.type === 'SUMMARY') {
                  <button type="button" class="btn btn-primary btn-sm" (click)="openSummaryById.emit(node.entityId)">
                    Abrir Resumo →
                  </button>
                } @else if (node.type === 'CONCEPT') {
                  <button type="button" class="btn btn-ai btn-sm action-ellipsis" (click)="generateFromConcept.emit(node.label)">
                    ✦ Gerar resumo: "{{ truncate(node.label, 15) }}"
                  </button>
                  <button type="button" class="btn btn-secondary btn-sm" (click)="searchConcept.emit(node.label)">
                    ⌕ Buscar resumos com este tema
                  </button>
                } @else if (node.type === 'DISCIPLINE') {
                  <button type="button" class="btn btn-secondary btn-sm" (click)="filterDiscipline.emit(node.entityId)">
                    Focar nesta disciplina
                  </button>
                }
              </div>

              <div class="neighbors-block">
                <h4>Conexões diretas ({{ neighborsOf(node.id).length }})</h4>
                <ul class="neighbors-list">
                  @for (nb of neighborsOf(node.id); track nb.node.id + nb.relation) {
                    <li>
                      <button type="button" class="neighbor-btn" (click)="selectNode(nb.node)">
                        <span class="dot" [style.background]="nb.node.colorHex"></span>
                        <span class="nb-label">{{ nb.node.label }}</span>
                        <span class="nb-rel">{{ nb.relation }}</span>
                      </button>
                    </li>
                  }
                </ul>
              </div>
            </div>
          } @else {
            <div class="inspector-empty">
              <h3>Explore as conexões</h3>
              <p>Clique (ou navegue com Tab) em qualquer nó do grafo para inspecionar suas conexões semânticas, abrir o resumo ou gerar um novo estudo via IA.</p>

              @if (positionedNodes().length) {
                <div class="quick-concepts">
                  <h4>Conceitos mais conectados:</h4>
                  <div class="quick-chips">
                    @for (c of topConcepts(); track c.id) {
                      <button type="button" class="tag-chip" (click)="selectNode(c)">
                        {{ c.label }} ({{ c.degree }})
                      </button>
                    }
                  </div>
                </div>
              }
            </div>
          }
        </aside>
      </div>
    </section>
  `,
  styles: [`
    .graph-shell {
      background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: var(--radius-lg);
      padding: 20px; box-shadow: var(--shadow-sm); display: flex; flex-direction: column; gap: 14px;
    }
    .graph-toolbar { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; flex-wrap: wrap; }
    .graph-title { margin: 0; font-size: 1.25rem; }
    .graph-sub { margin: 3px 0 0; font-size: 0.85rem; color: var(--text-muted); }
    .toolbar-controls { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
    .toolbar-controls .select { width: auto; min-width: 190px; }
    .stats-strip {
      display: flex; flex-wrap: wrap; gap: 16px; font-size: 0.82rem; color: var(--text-secondary);
      padding: 8px 12px; background: var(--bg-subtle); border-radius: var(--radius-sm);
    }
    .legend-dot { display: inline-block; width: 10px; height: 10px; border-radius: 999px; margin-right: 4px; vertical-align: middle; }
    .legend-dot.disc { width: 12px; height: 12px; background: var(--brand-primary); }
    .legend-dot.sum { width: 8px; height: 8px; background: var(--brand-primary); opacity: 0.78; }
    .legend-dot.concept { background: #f59e0b; }
    .graph-grid { display: grid; grid-template-columns: 1fr 300px; gap: 16px; min-height: 520px; }
    .canvas-wrap {
      border: 1px solid var(--border-subtle); border-radius: var(--radius-md);
      background: radial-gradient(circle at 1px 1px, var(--graph-dot) 1px, transparent 0) 0 0 / 24px 24px, var(--bg-page);
      overflow: hidden; position: relative; min-height: 480px;
    }
    .graph-svg { width: 100%; height: 520px; display: block; }
    .node-group { cursor: pointer; transition: opacity 0.15s ease; }
    .node-group:hover circle { filter: brightness(1.12); }
    .dimmed { opacity: 0.16; }
    .node-label {
      font-size: 11px; font-weight: 600; fill: var(--text-primary); text-anchor: middle;
      paint-order: stroke; stroke: var(--graph-label-stroke); stroke-width: 3px; stroke-linejoin: round; pointer-events: none;
    }
    .edge-label { font-size: 9.5px; fill: var(--warning); font-weight: 600; text-anchor: middle; pointer-events: none; }
    .inspector-panel {
      border: 1px solid var(--border-subtle); border-radius: var(--radius-md);
      padding: 16px; background: var(--bg-page); display: flex; flex-direction: column;
    }
    .inspector-content, .inspector-empty { display: flex; flex-direction: column; gap: 10px; }
    .type-pill { align-self: flex-start; padding: 3px 9px; border-radius: 999px; font-size: 0.76rem; font-weight: 700; }
    .inspector-title { margin: 0; font-size: 1.05rem; }
    .inspector-sub { margin: 0; font-size: 0.84rem; color: var(--text-muted); }
    .inspector-actions { display: flex; flex-direction: column; gap: 6px; margin-top: 4px; }
    .action-ellipsis { max-width: 100%; overflow: hidden; text-overflow: ellipsis; }
    .neighbors-block h4, .quick-concepts h4 { margin: 8px 0 6px; font-size: 0.82rem; color: var(--text-secondary); }
    .neighbors-list { list-style: none; padding: 0; margin: 0; display: flex; flex-direction: column; gap: 5px; max-height: 240px; overflow-y: auto; }
    .neighbor-btn {
      width: 100%; display: flex; align-items: center; gap: 7px; text-align: left;
      padding: 6px 8px; border-radius: var(--radius-sm); border: 1px solid var(--border-subtle);
      background: var(--bg-surface); cursor: pointer; font-size: 0.8rem;
    }
    .neighbor-btn:hover { border-color: var(--brand-primary); }
    .dot { width: 8px; height: 8px; border-radius: 999px; flex-shrink: 0; }
    .nb-label { flex: 1; font-weight: 600; color: var(--text-primary); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .nb-rel { font-size: 0.72rem; color: var(--text-muted); }
    .quick-chips { display: flex; flex-wrap: wrap; gap: 6px; }
    .empty-graph { height: 100%; display: grid; place-items: center; padding: 30px; text-align: center; color: var(--text-muted); }
    @media (max-width: 960px) { .graph-grid { grid-template-columns: 1fr; } }
  `]
})
export class KnowledgeGraphComponent implements OnChanges {
  @Input() graph: KnowledgeGraph | null = null;
  @Input() disciplines: Discipline[] = [];
  @Input() selectedDisciplineId: string | null = null;

  @Output() filterDiscipline = new EventEmitter<string | null>();
  @Output() openSummaryById = new EventEmitter<string>();
  @Output() generateFromConcept = new EventEmitter<string>();
  @Output() searchConcept = new EventEmitter<string>();
  @Output() goHome = new EventEmitter<void>();

  readonly positionedNodes = signal<PositionedNode[]>([]);
  readonly selectedNode = signal<PositionedNode | null>(null);
  readonly zoom = signal(1);

  readonly viewBox = computed(() => {
    const w = 920 / this.zoom();
    const h = 580 / this.zoom();
    const x = (920 - w) / 2;
    const y = (580 - h) / 2;
    return `${x} ${y} ${w} ${h}`;
  });

  readonly resolvedEdges = computed(() => {
    const map = new Map(this.positionedNodes().map(n => [n.id, n]));
    return (this.graph?.edges ?? [])
      .map(e => {
        const s = map.get(e.source);
        const t = map.get(e.target);
        if (!s || !t) return null;
        return { ...e, x1: s.x, y1: s.y, x2: t.x, y2: t.y };
      })
      .filter((e): e is GraphEdge & { x1: number; y1: number; x2: number; y2: number } => e !== null);
  });

  readonly topConcepts = computed(() =>
    [...this.positionedNodes()]
      .filter(n => n.type === 'CONCEPT')
      .sort((a, b) => b.degree - a.degree)
      .slice(0, 8)
  );

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['graph']) {
      this.selectedNode.set(null);
      this.computeForceLayout();
    }
  }

  selectNode(node: PositionedNode): void {
    this.selectedNode.set(this.selectedNode()?.id === node.id ? null : node);
  }

  zoomIn(): void {
    this.zoom.set(Math.min(2.2, +(this.zoom() + 0.2).toFixed(2)));
  }

  zoomOut(): void {
    this.zoom.set(Math.max(0.65, +(this.zoom() - 0.2).toFixed(2)));
  }

  resetView(): void {
    this.zoom.set(1);
    this.selectedNode.set(null);
  }

  isNodeDimmed(nodeId: string): boolean {
    const sel = this.selectedNode();
    if (!sel) return false;
    if (sel.id === nodeId) return false;
    return !(this.graph?.edges ?? []).some(
      e => (e.source === sel.id && e.target === nodeId) || (e.target === sel.id && e.source === nodeId)
    );
  }

  isEdgeDimmed(edge: GraphEdge): boolean {
    const sel = this.selectedNode();
    if (!sel) return false;
    return edge.source !== sel.id && edge.target !== sel.id;
  }

  neighborsOf(nodeId: string): { node: PositionedNode; relation: string }[] {
    const map = new Map(this.positionedNodes().map(n => [n.id, n]));
    const list: { node: PositionedNode; relation: string }[] = [];
    for (const edge of this.graph?.edges ?? []) {
      if (edge.source === nodeId && map.has(edge.target)) {
        list.push({ node: map.get(edge.target)!, relation: edge.label });
      } else if (edge.target === nodeId && map.has(edge.source)) {
        list.push({ node: map.get(edge.source)!, relation: edge.label });
      }
    }
    return list;
  }

  nodeTypeLabel(type: GraphNode['type']): string {
    switch (type) {
      case 'DISCIPLINE': return 'Disciplina';
      case 'SUMMARY': return 'Resumo de Aula';
      default: return 'Conceito / Tag';
    }
  }

  truncate(text: string, max: number): string {
    return text.length <= max ? text : text.slice(0, max - 1) + '…';
  }

  /**
   * Simulador de forca (Fruchterman-Reingold simplificado) deterministico em TypeScript puro.
   */
  private computeForceLayout(): void {
    const rawNodes = this.graph?.nodes ?? [];
    const edges = this.graph?.edges ?? [];
    if (!rawNodes.length) {
      this.positionedNodes.set([]);
      return;
    }

    const width = 920;
    const height = 580;
    const cx = width / 2;
    const cy = height / 2;

    const nodes: PositionedNode[] = rawNodes.map((n, i) => {
      const angle = (2 * Math.PI * i) / rawNodes.length;
      const ring = n.type === 'DISCIPLINE' ? 115 : n.type === 'SUMMARY' ? 185 : 235;
      const r = n.type === 'DISCIPLINE' ? 18 : n.type === 'SUMMARY' ? 13 : Math.min(13, 8 + n.degree);
      return {
        ...n,
        x: cx + Math.cos(angle) * ring,
        y: cy + Math.sin(angle) * ring,
        r
      };
    });

    const byId = new Map(nodes.map(n => [n.id, n]));
    const iterations = 110;
    const repulsion = 4200;
    const springLength = 105;

    for (let iter = 0; iter < iterations; iter++) {
      const dx = new Map<string, number>();
      const dy = new Map<string, number>();
      for (const n of nodes) {
        dx.set(n.id, 0);
        dy.set(n.id, 0);
      }

      // Repulsao entre pares
      for (let i = 0; i < nodes.length; i++) {
        for (let j = i + 1; j < nodes.length; j++) {
          const a = nodes[i];
          const b = nodes[j];
          const vx = a.x - b.x || 0.01;
          const vy = a.y - b.y || 0.01;
          const dist = Math.max(24, Math.hypot(vx, vy));
          const force = repulsion / (dist * dist);
          const fx = (vx / dist) * force;
          const fy = (vy / dist) * force;
          dx.set(a.id, dx.get(a.id)! + fx);
          dy.set(a.id, dy.get(a.id)! + fy);
          dx.set(b.id, dx.get(b.id)! - fx);
          dy.set(b.id, dy.get(b.id)! - fy);
        }
      }

      // Atracao pelas arestas
      for (const e of edges) {
        const a = byId.get(e.source);
        const b = byId.get(e.target);
        if (!a || !b) continue;
        const vx = b.x - a.x;
        const vy = b.y - a.y;
        const dist = Math.max(1, Math.hypot(vx, vy));
        const force = (dist - springLength) * 0.045;
        const fx = (vx / dist) * force;
        const fy = (vy / dist) * force;
        dx.set(a.id, dx.get(a.id)! + fx);
        dy.set(a.id, dy.get(a.id)! + fy);
        dx.set(b.id, dx.get(b.id)! - fx);
        dy.set(b.id, dy.get(b.id)! - fy);
      }

      // Gravidade suave para manter dentro do canvas
      const cooling = 1 - iter / (iterations + 20);
      for (const n of nodes) {
        const gx = (cx - n.x) * 0.018;
        const gy = (cy - n.y) * 0.018;
        const stepX = Math.max(-18, Math.min(18, (dx.get(n.id)! + gx) * cooling));
        const stepY = Math.max(-18, Math.min(18, (dy.get(n.id)! + gy) * cooling));
        n.x = Math.max(60, Math.min(width - 60, n.x + stepX));
        n.y = Math.max(45, Math.min(height - 55, n.y + stepY));
      }
    }

    this.positionedNodes.set(nodes);
  }
}
