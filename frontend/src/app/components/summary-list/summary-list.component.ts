import { Component, ElementRef, EventEmitter, HostListener, Input, Output, ViewChild, inject, signal } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Discipline, Lesson, SearchParams, Summary, TagStat } from '../../models/study.models';
import { MarkdownService } from '../../services/markdown.service';

@Component({
  selector: 'app-summary-list',
  standalone: true,
  imports: [CommonModule, FormsModule, DatePipe],
  template: `
    <section class="list-view" aria-label="Busca e listagem de resumos">
      <div class="list-header">
        <div>
          <h1 class="page-title">Resumos</h1>
          <p class="page-sub" role="status" aria-live="polite">
            @if (loading) {
              Buscando...
            } @else {
              {{ totalItems }} {{ totalItems === 1 ? 'resumo' : 'resumos' }}
              @if (params.q?.trim()) { para "{{ params.q }}" }
            }
          </p>
        </div>

        <div class="header-actions">
          <button type="button" class="btn btn-ghost btn-sm" (click)="goHome.emit()">
            ← Início
          </button>
          <button type="button" class="btn btn-primary btn-sm" (click)="newSummary.emit()">
            + Novo resumo
          </button>
        </div>
      </div>

      <!-- Barra minimalista: 1 input de busca + botao retratil Filtros -->
      <div class="search-bar-row">
        <div class="search-input-wrap">
          <label for="global-search" class="sr-only">Buscar em títulos, tags e conteúdo dos resumos</label>
          <span class="search-icon" aria-hidden="true">⌕</span>
          <input
            #searchInput
            id="global-search"
            type="text"
            class="input search-input"
            [ngModel]="params.q ?? ''"
            (ngModelChange)="onQueryChange($event)"
            placeholder="Buscar em títulos, tags e conteúdo... (/)"
            autocomplete="off" />
          @if (params.q) {
            <button type="button" class="clear-btn" aria-label="Limpar busca" (click)="onQueryChange('')">×</button>
          }
        </div>

        <button
          type="button"
          class="btn btn-secondary btn-sm filter-toggle"
          [class.has-filters]="activeFilterCount() > 0"
          [attr.aria-expanded]="filtersOpen()"
          (click)="filtersOpen.set(!filtersOpen())">
          Filtros @if (activeFilterCount() > 0) { ({{ activeFilterCount() }}) }
        </button>

        @if (hasActiveFilters()) {
          <button type="button" class="btn btn-ghost btn-sm" (click)="resetFilters.emit()">
            Limpar
          </button>
        }
      </div>

      <!-- Progressive Disclosure: filtros e tags expandem sob demanda -->
      @if (filtersOpen()) {
        <div class="filters-drawer">
          <div class="filters-grid">
            <div class="filter-group">
              <label for="filter-discipline">Disciplina</label>
              <select
                id="filter-discipline"
                class="select"
                [ngModel]="params.disciplineId ?? ''"
                (ngModelChange)="onDisciplineFilter($event)">
                <option value="">Todas</option>
                @for (d of disciplines; track d.id) {
                  <option [value]="d.id">{{ d.name }}</option>
                }
              </select>
            </div>

            <div class="filter-group">
              <label for="filter-lesson">Aula</label>
              <select
                id="filter-lesson"
                class="select"
                [ngModel]="params.lessonId ?? ''"
                (ngModelChange)="onLessonFilter($event)">
                <option value="">Todas</option>
                @for (l of filteredLessons(); track l.id) {
                  <option [value]="l.id">{{ l.disciplineName }} — {{ l.title }}</option>
                }
              </select>
            </div>

            <div class="filter-group">
              <label for="filter-sort">Ordenar por</label>
              <select
                id="filter-sort"
                class="select"
                [ngModel]="params.sortBy"
                (ngModelChange)="onSortChange($event)">
                <option value="date">Data</option>
                <option value="relevance">Relevância</option>
                <option value="size">Tamanho</option>
              </select>
            </div>

            <div class="filter-group">
              <label for="filter-dir">Direção</label>
              <select
                id="filter-dir"
                class="select"
                [ngModel]="params.sortDir"
                (ngModelChange)="onDirChange($event)">
                <option value="desc">Maior / Recente</option>
                <option value="asc">Menor / Antigo</option>
              </select>
            </div>
          </div>

          @if (tags.length) {
            <div class="tags-filter" role="group" aria-label="Filtrar por palavras-chave">
              <span class="tags-label">Tags:</span>
              @for (tag of tags; track tag.id) {
                <button
                  type="button"
                  class="tag-chip"
                  [class.active]="isTagSelected(tag.name)"
                  [attr.aria-pressed]="isTagSelected(tag.name)"
                  (click)="toggleTag(tag.name)">
                  #{{ tag.name }}
                </button>
              }
            </div>
          }
        </div>
      }

      <!-- Chips ativos visiveis mesmo com o drawer fechado -->
      @if (!filtersOpen() && (params.tags?.length || params.disciplineId || params.lessonId)) {
        <div class="active-pills">
          @if (activeDisciplineName(); as discName) {
            <button type="button" class="tag-chip active" (click)="onDisciplineFilter('')">
              Disciplina: {{ discName }} ×
            </button>
          }
          @if (activeLessonTitle(); as lessonName) {
            <button type="button" class="tag-chip active" (click)="onLessonFilter('')">
              Aula: {{ lessonName }} ×
            </button>
          }
          @for (tag of params.tags ?? []; track tag) {
            <button type="button" class="tag-chip active" (click)="toggleTag(tag)">
              #{{ tag }} ×
            </button>
          }
        </div>
      }

      @if (!loading && summaries.length === 0) {
        <div class="empty-box">
          <h3>{{ hasActiveFilters() ? 'Nenhum resumo encontrado' : 'Seu espaço está limpo' }}</h3>
          <p>
            @if (hasActiveFilters()) {
              Tente ajustar sua busca ou limpar os filtros ativos.
            } @else {
              Envie um arquivo PDF/DOCX/TXT, peça ao Assistente IA sobre um tema ou escreva manualmente.
            }
          </p>
          <div class="empty-actions">
            @if (hasActiveFilters()) {
              <button type="button" class="btn btn-secondary btn-sm" (click)="resetFilters.emit()">Limpar filtros</button>
            }
            <button type="button" class="btn btn-primary btn-sm" (click)="newSummary.emit()">+ Criar resumo</button>
          </div>
        </div>
      }

      <div class="cards-grid">
        @for (item of summaries; track item.id) {
          <article class="summary-card" (click)="openSummary.emit(item)">
            <div class="card-top">
              <span class="disc-badge">
                <span class="dot" [style.background]="item.disciplineColorHex"></span>
                {{ item.disciplineName }}
              </span>
              <div class="top-badges">
                @if (item.relevanceScore !== null && params.q?.trim()) {
                  <span class="score-badge">{{ item.relevanceScore | number:'1.2-2' }}</span>
                }
                @if (item.sourceType !== 'MANUAL') {
                  <span class="badge badge-ai">✦ IA</span>
                }
              </div>
            </div>

            <h3 class="card-title">
              <button type="button" class="title-link" (click)="openSummary.emit(item); $event.stopPropagation()">
                {{ item.title }}
              </button>
            </h3>

            <p class="card-snippet" [innerHTML]="markdown.renderSearchSnippet(item.snippet)"></p>

            @if (item.tags.length) {
              <div class="card-tags">
                @for (tag of item.tags.slice(0, 4); track tag) {
                  <button
                    type="button"
                    class="tag-chip"
                    [class.active]="isTagSelected(tag)"
                    (click)="toggleTag(tag); $event.stopPropagation()">
                    #{{ tag }}
                  </button>
                }
              </div>
            }

            <div class="card-footer">
              <span>{{ item.lessonTitle }}</span>
              <span>{{ item.readingMinutes }} min · {{ item.updatedAt | date:'dd/MM' }}</span>
            </div>
          </article>
        }
      </div>

      @if (totalPages > 1) {
        <nav class="pagination-bar" aria-label="Paginação de resumos">
          <button
            type="button"
            class="btn btn-secondary btn-sm"
            [disabled]="(params.page ?? 0) <= 0"
            (click)="goToPage((params.page ?? 0) - 1)">
            ← Anterior
          </button>
          <span class="page-indicator">
            Página <strong>{{ (params.page ?? 0) + 1 }}</strong> de <strong>{{ totalPages }}</strong>
          </span>
          <button
            type="button"
            class="btn btn-secondary btn-sm"
            [disabled]="(params.page ?? 0) + 1 >= totalPages"
            (click)="goToPage((params.page ?? 0) + 1)">
            Próxima →
          </button>
        </nav>
      }
    </section>
  `,
  styles: [`
    .list-view { max-width: 980px; margin: 0 auto; display: flex; flex-direction: column; gap: 16px; }
    .list-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
    .header-actions { display: flex; align-items: center; gap: 8px; }
    .page-title { margin: 0; font-size: 1.5rem; font-weight: 600; letter-spacing: -0.02em; }
    .page-sub { margin: 2px 0 0; font-size: 0.84rem; color: var(--text-muted); }

    .search-bar-row { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
    .search-input-wrap { position: relative; flex: 1; min-width: 240px; }
    .search-icon { position: absolute; left: 14px; top: 50%; transform: translateY(-50%); color: var(--text-muted); font-size: 1.05rem; pointer-events: none; }
    .search-input { padding-left: 38px; padding-right: 34px; border-radius: var(--radius-pill); }
    .clear-btn {
      position: absolute; right: 10px; top: 50%; transform: translateY(-50%);
      border: none; background: transparent; color: var(--text-muted); cursor: pointer; font-size: 1.1rem;
    }
    .filter-toggle.has-filters { border-color: var(--brand-primary-border); color: var(--brand-primary); background: var(--brand-primary-soft); }

    .filters-drawer {
      background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: var(--radius-md);
      padding: 14px; display: flex; flex-direction: column; gap: 12px;
    }
    .filters-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(160px, 1fr)); gap: 10px; }
    .filter-group { display: flex; flex-direction: column; gap: 4px; }
    .filter-group label { font-size: 0.76rem; font-weight: 600; color: var(--text-muted); }
    .tags-filter { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; padding-top: 8px; border-top: 1px solid var(--border-subtle); }
    .tags-label { font-size: 0.78rem; font-weight: 600; color: var(--text-muted); margin-right: 4px; }
    .active-pills { display: flex; flex-wrap: wrap; gap: 6px; }

    .cards-grid { display: grid; grid-template-columns: repeat(auto-fill, minmax(290px, 1fr)); gap: 12px; }
    .summary-card {
      background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: var(--radius-md);
      padding: 16px; display: flex; flex-direction: column; gap: 10px; cursor: pointer;
      transition: border-color 0.15s ease, background-color 0.15s ease, transform 0.12s ease;
    }
    .summary-card:hover { border-color: var(--border-color); background: var(--bg-elevated); transform: translateY(-1px); }
    .card-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
    .disc-badge { display: inline-flex; align-items: center; gap: 6px; font-size: 0.78rem; font-weight: 500; color: var(--text-muted); }
    .dot { width: 7px; height: 7px; border-radius: 50%; }
    .top-badges { display: flex; align-items: center; gap: 6px; }
    .score-badge { font-size: 0.72rem; font-family: var(--font-mono); background: var(--warning-soft); color: var(--warning); padding: 2px 6px; border-radius: 4px; }
    .card-title { margin: 0; font-size: 1rem; line-height: 1.35; }
    .title-link {
      background: transparent; border: none; padding: 0; text-align: left; font-weight: 600;
      color: var(--text-primary); cursor: pointer; font-size: inherit; line-height: inherit;
    }
    .card-snippet {
      margin: 0; font-size: 0.84rem; color: var(--text-muted); line-height: 1.5;
      display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
    }
    .card-tags { display: flex; flex-wrap: wrap; gap: 5px; margin-top: auto; }
    .card-footer {
      display: flex; justify-content: space-between; gap: 8px; font-size: 0.75rem; color: var(--text-muted);
      padding-top: 8px; border-top: 1px solid var(--border-subtle);
    }
    .card-footer span:first-child { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .empty-box {
      background: var(--bg-surface); border: 1px dashed var(--border-color); border-radius: var(--radius-lg);
      padding: 44px 20px; text-align: center; display: flex; flex-direction: column; align-items: center; gap: 10px;
    }
    .empty-box h3 { margin: 0; font-size: 1.05rem; font-weight: 600; }
    .empty-box p { margin: 0; color: var(--text-muted); max-width: 440px; font-size: 0.88rem; }
    .empty-actions { display: flex; gap: 8px; margin-top: 6px; }
    .pagination-bar { display: flex; align-items: center; justify-content: center; gap: 14px; padding-top: 8px; }
    .page-indicator { font-size: 0.84rem; color: var(--text-muted); }
  `]
})
export class SummaryListComponent {
  readonly markdown = inject(MarkdownService);

  @ViewChild('searchInput') searchInputRef?: ElementRef<HTMLInputElement>;

  @Input() summaries: Summary[] = [];
  @Input() totalItems = 0;
  @Input() totalPages = 0;
  @Input() loading = false;
  @Input() disciplines: Discipline[] = [];
  @Input() lessons: Lesson[] = [];
  @Input() tags: TagStat[] = [];
  @Input() params: SearchParams = { sortBy: 'date', sortDir: 'desc' };

  @Output() paramsChange = new EventEmitter<SearchParams>();
  @Output() resetFilters = new EventEmitter<void>();
  @Output() openSummary = new EventEmitter<Summary>();
  @Output() newSummary = new EventEmitter<void>();
  @Output() goHome = new EventEmitter<void>();

  readonly filtersOpen = signal(false);

  @HostListener('window:keydown', ['$event'])
  onKeyDown(event: KeyboardEvent): void {
    const target = event.target as HTMLElement | null;
    const isTyping = target && (target.tagName === 'INPUT' || target.tagName === 'TEXTAREA' || target.tagName === 'SELECT');
    if (event.key === '/' && !isTyping) {
      event.preventDefault();
      this.searchInputRef?.nativeElement.focus();
    }
  }

  filteredLessons(): Lesson[] {
    if (!this.params.disciplineId) return this.lessons;
    return this.lessons.filter(l => l.disciplineId === this.params.disciplineId);
  }

  activeDisciplineName(): string | null {
    if (!this.params.disciplineId) return null;
    return this.disciplines.find(d => d.id === this.params.disciplineId)?.name ?? null;
  }

  activeLessonTitle(): string | null {
    if (!this.params.lessonId) return null;
    return this.lessons.find(l => l.id === this.params.lessonId)?.title ?? null;
  }

  activeFilterCount(): number {
    let count = 0;
    if (this.params.disciplineId) count++;
    if (this.params.lessonId) count++;
    if (this.params.tags?.length) count += this.params.tags.length;
    if (this.params.sortBy !== 'date' && !this.params.q?.trim()) count++;
    return count;
  }

  hasActiveFilters(): boolean {
    return Boolean(
      this.params.q?.trim() ||
      this.params.disciplineId ||
      this.params.lessonId ||
      (this.params.tags && this.params.tags.length > 0)
    );
  }

  isTagSelected(tag: string): boolean {
    return (this.params.tags ?? []).includes(tag);
  }

  onQueryChange(q: string): void {
    const wasEmpty = !this.params.q?.trim();
    const isNowFilled = Boolean(q.trim());
    let sortBy = this.params.sortBy;
    if (wasEmpty && isNowFilled) {
      sortBy = 'relevance';
    } else if (!isNowFilled && sortBy === 'relevance') {
      sortBy = 'date';
    }
    this.paramsChange.emit({ ...this.params, q, sortBy, page: 0 });
  }

  onDisciplineFilter(disciplineId: string): void {
    this.paramsChange.emit({ ...this.params, disciplineId: disciplineId || null, lessonId: null, page: 0 });
  }

  onLessonFilter(lessonId: string): void {
    this.paramsChange.emit({ ...this.params, lessonId: lessonId || null, page: 0 });
  }

  onSortChange(sortBy: 'date' | 'relevance' | 'size'): void {
    this.paramsChange.emit({ ...this.params, sortBy, page: 0 });
  }

  onDirChange(sortDir: 'asc' | 'desc'): void {
    this.paramsChange.emit({ ...this.params, sortDir, page: 0 });
  }

  toggleTag(tag: string): void {
    const current = new Set(this.params.tags ?? []);
    if (current.has(tag)) {
      current.delete(tag);
    } else {
      current.add(tag);
    }
    this.paramsChange.emit({ ...this.params, tags: Array.from(current), page: 0 });
  }

  goToPage(page: number): void {
    if (page < 0 || page >= this.totalPages) return;
    this.paramsChange.emit({ ...this.params, page });
  }
}
