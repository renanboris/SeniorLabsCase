import { Component, EventEmitter, Input, Output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Discipline, Lesson } from '../../models/study.models';

@Component({
  selector: 'app-sidebar-tree',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <nav class="sidebar-nav" aria-label="Navegação principal e disciplinas">
      <button
        type="button"
        class="new-chat-btn"
        (click)="newSummary.emit()">
        <span class="plus-badge" aria-hidden="true">+</span>
        <span>Novo resumo</span>
      </button>

      <div class="nav-links" role="group" aria-label="Seções principais">
        <button type="button" class="nav-link" [class.active]="activeView === 'home'" (click)="goHome.emit()">
          <span class="nav-ico" aria-hidden="true">⌂</span>
          <span>Início</span>
        </button>
        <button
          type="button"
          class="nav-link"
          [class.active]="activeView === 'list' && !selectedDisciplineId && !selectedLessonId"
          (click)="selectAll.emit()">
          <span class="nav-ico" aria-hidden="true">▤</span>
          <span>Resumos</span>
          @if (totalSummariesCount() > 0) {
            <span class="count-pill">{{ totalSummariesCount() }}</span>
          }
        </button>
        <button type="button" class="nav-link" [class.active]="activeView === 'graph'" (click)="goGraph.emit()">
          <span class="nav-ico" aria-hidden="true">◎</span>
          <span>Mapa de Conhecimento</span>
        </button>
      </div>

      <div class="section-divider">
        <span class="section-label">Disciplinas</span>
        <button
          type="button"
          class="add-disc-btn"
          title="Criar nova disciplina"
          aria-label="Criar nova disciplina"
          (click)="openNewDisciplineForm()">
          +
        </button>
      </div>

      @if (showDisciplineForm()) {
        <form class="inline-form" (ngSubmit)="submitDiscipline()" aria-label="Formulário de disciplina">
          <div class="field">
            <label for="disc-name">{{ editingDisciplineId() ? 'Editar disciplina' : 'Nova disciplina' }}</label>
            <input
              id="disc-name"
              name="discName"
              class="input"
              type="text"
              [(ngModel)]="disciplineName"
              placeholder="Ex.: Matemática"
              required
              maxlength="120" />
          </div>
          <div class="field">
            <label for="disc-desc">Descrição (opcional)</label>
            <input
              id="disc-desc"
              name="discDesc"
              class="input"
              type="text"
              [(ngModel)]="disciplineDesc"
              placeholder="Tema geral da matéria"
              maxlength="300" />
          </div>
          <div class="color-row">
            @for (color of palette; track color) {
              <button
                type="button"
                class="color-dot"
                [style.background]="color"
                [class.selected]="disciplineColor === color"
                [attr.aria-label]="'Selecionar cor ' + color"
                (click)="disciplineColor = color">
              </button>
            }
          </div>
          <div class="form-actions">
            <button type="button" class="btn btn-ghost btn-sm" (click)="closeDisciplineForm()">Cancelar</button>
            <button type="submit" class="btn btn-primary btn-sm" [disabled]="!disciplineName.trim()">Salvar</button>
          </div>
        </form>
      }

      <ul class="tree-list" role="list">
        @for (disc of disciplines; track disc.id) {
          <li class="disc-item">
            <div class="disc-row" [class.active]="selectedDisciplineId === disc.id && !selectedLessonId && activeView === 'list'">
              <button
                type="button"
                class="expand-btn"
                [attr.aria-expanded]="isExpanded(disc.id)"
                [attr.aria-label]="'Expandir aulas de ' + disc.name"
                (click)="toggleExpand(disc.id)">
                {{ isExpanded(disc.id) ? '▾' : '▸' }}
              </button>

              <button
                type="button"
                class="disc-select"
                (click)="selectDiscipline.emit(disc.id)">
                <span class="dot" [style.background]="disc.colorHex" aria-hidden="true"></span>
                <span class="disc-name">{{ disc.name }}</span>
              </button>

              <div class="row-actions">
                <button
                  type="button"
                  class="icon-btn"
                  title="Nova aula e resumo em {{ disc.name }}"
                  [attr.aria-label]="'Criar nova aula e resumo em ' + disc.name"
                  (click)="newLessonSummaryForDiscipline.emit(disc)">+</button>
                <button
                  type="button"
                  class="icon-btn"
                  title="Editar disciplina"
                  [attr.aria-label]="'Editar disciplina ' + disc.name"
                  (click)="openEditDisciplineForm(disc)">✎</button>
                <button
                  type="button"
                  class="icon-btn danger"
                  title="Excluir disciplina"
                  [attr.aria-label]="'Excluir disciplina ' + disc.name"
                  (click)="deleteDiscipline.emit(disc)">×</button>
              </div>
            </div>

            @if (lessonFormDisciplineId() === disc.id) {
              <form class="inline-form nested" (ngSubmit)="submitLesson(disc.id)" aria-label="Formulário de edição de aula">
                <div class="field">
                  <label [for]="'lesson-title-' + disc.id">Editar aula</label>
                  <input
                    [id]="'lesson-title-' + disc.id"
                    name="lessonTitle"
                    class="input"
                    type="text"
                    [(ngModel)]="lessonTitle"
                    placeholder="Ex.: Aula 03 — Funções"
                    required
                    maxlength="180" />
                </div>
                <div class="form-actions">
                  <button type="button" class="btn btn-ghost btn-sm" (click)="closeLessonForm()">Cancelar</button>
                  <button type="submit" class="btn btn-primary btn-sm" [disabled]="!lessonTitle.trim()">Salvar</button>
                </div>
              </form>
            }

            @if (isExpanded(disc.id)) {
              <ul class="lesson-list" role="list">
                @for (lesson of lessonsOf(disc.id); track lesson.id) {
                  <li class="lesson-row" [class.active]="selectedLessonId === lesson.id">
                    <button
                      type="button"
                      class="lesson-select"
                      (click)="selectLesson.emit(lesson)">
                      <span class="status-dot" [class.has-summary]="lesson.hasSummary" [title]="lesson.hasSummary ? 'Com resumo' : 'Sem resumo'"></span>
                      <span class="lesson-title">{{ lesson.title }}</span>
                    </button>
                    <div class="row-actions">
                      <button
                        type="button"
                        class="icon-btn"
                        [title]="lesson.hasSummary ? 'Editar resumo' : 'Criar resumo'"
                        [attr.aria-label]="'Criar ou editar resumo da aula ' + lesson.title"
                        (click)="createSummaryForLesson.emit(lesson)">✦</button>
                      <button
                        type="button"
                        class="icon-btn"
                        title="Renomear aula"
                        [attr.aria-label]="'Editar aula ' + lesson.title"
                        (click)="openEditLessonForm(lesson)">✎</button>
                      <button
                        type="button"
                        class="icon-btn danger"
                        title="Excluir aula"
                        [attr.aria-label]="'Excluir aula ' + lesson.title"
                        (click)="deleteLesson.emit(lesson)">×</button>
                    </div>
                  </li>
                }
              </ul>
            }
          </li>
        } @empty {
          <li class="empty-state">Nenhuma disciplina ainda.</li>
        }
      </ul>
    </nav>
  `,
  styles: [`
    .sidebar-nav {
      display: flex; flex-direction: column; gap: 10px;
      padding: 12px 8px 12px 12px; height: 100%; overflow-y: auto;
      scrollbar-gutter: stable;
      scrollbar-width: thin;
      scrollbar-color: transparent transparent;
    }
    .sidebar-nav:hover {
      scrollbar-color: var(--scrollbar-thumb) transparent;
    }
    .sidebar-nav::-webkit-scrollbar {
      width: 5px;
    }
    .sidebar-nav::-webkit-scrollbar-track {
      background: transparent;
    }
    .sidebar-nav::-webkit-scrollbar-thumb {
      background: transparent;
      border-radius: 999px;
      transition: background-color 0.2s ease;
    }
    .sidebar-nav:hover::-webkit-scrollbar-thumb {
      background: var(--scrollbar-thumb);
    }
    .sidebar-nav::-webkit-scrollbar-thumb:hover {
      background: var(--scrollbar-thumb-hover);
    }
    .new-chat-btn {
      display: flex; align-items: center; gap: 10px; width: 100%;
      padding: 10px 12px; border-radius: var(--radius-md);
      border: 1px solid var(--border-color);
      background: transparent; color: var(--text-primary);
      font-weight: 600; font-size: 0.88rem; cursor: pointer;
      transition: background-color 0.14s ease, border-color 0.14s ease;
    }
    .new-chat-btn:hover { background: var(--bg-hover); border-color: var(--text-muted); }
    .plus-badge {
      width: 22px; height: 22px; border-radius: 50%;
      background: var(--brand-primary); color: var(--brand-primary-contrast);
      display: grid; place-items: center; font-weight: 800; font-size: 0.95rem;
    }
    .nav-links { display: flex; flex-direction: column; gap: 2px; }
    .nav-link {
      display: flex; align-items: center; gap: 10px; width: 100%;
      padding: 8px 10px; border-radius: var(--radius-sm);
      border: none; background: transparent; color: var(--text-muted);
      font-size: 0.87rem; font-weight: 500; cursor: pointer; text-align: left;
      transition: background-color 0.12s ease, color 0.12s ease;
    }
    .nav-link:hover { background: var(--bg-hover); color: var(--text-primary); }
    .nav-link.active { background: var(--bg-subtle); color: var(--text-primary); font-weight: 600; }
    .nav-ico { width: 18px; text-align: center; font-size: 0.95rem; opacity: 0.85; }
    .count-pill {
      margin-left: auto; font-size: 0.72rem; font-weight: 600;
      padding: 1px 7px; border-radius: var(--radius-pill);
      background: var(--bg-hover); color: var(--text-secondary);
    }
    .section-divider {
      display: flex; align-items: center; justify-content: space-between;
      margin-top: 8px; padding: 10px 6px 2px;
      border-top: 1px solid var(--border-subtle);
    }
    .section-label { font-size: 0.74rem; font-weight: 600; text-transform: uppercase; letter-spacing: 0.05em; color: var(--text-muted); }
    .add-disc-btn {
      width: 24px; height: 24px; border-radius: 6px; border: none;
      background: transparent; color: var(--text-muted); cursor: pointer;
      font-size: 1.05rem; display: grid; place-items: center;
    }
    .add-disc-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
    .tree-list, .lesson-list { list-style: none; margin: 0; padding: 0; display: flex; flex-direction: column; gap: 2px; }
    .lesson-list { padding-left: 16px; margin-top: 2px; border-left: 1px solid var(--border-subtle); margin-left: 11px; }
    .disc-row, .lesson-row {
      display: flex; align-items: center; gap: 4px; border-radius: var(--radius-sm);
      padding: 4px 6px; transition: background-color 0.12s ease;
    }
    .disc-row:hover, .lesson-row:hover { background: var(--bg-hover); }
    .disc-row.active, .lesson-row.active { background: var(--bg-subtle); }
    .expand-btn {
      background: transparent; border: none; color: var(--text-muted); cursor: pointer;
      width: 20px; height: 20px; display: grid; place-items: center; border-radius: 4px; font-size: 0.75rem;
    }
    .disc-select, .lesson-select {
      flex: 1; min-width: 0; display: flex; align-items: center; gap: 8px;
      background: transparent; border: none; text-align: left; cursor: pointer;
      padding: 3px 2px; color: var(--text-secondary);
    }
    .disc-row:hover .disc-select, .lesson-row:hover .lesson-select,
    .disc-row.active .disc-select, .lesson-row.active .lesson-select { color: var(--text-primary); }
    .disc-name { font-weight: 500; font-size: 0.85rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; flex: 1; }
    .lesson-title { font-size: 0.82rem; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; flex: 1; }
    .dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
    .status-dot { width: 6px; height: 6px; border-radius: 50%; background: var(--border-color); flex-shrink: 0; }
    .status-dot.has-summary { background: var(--success); }

    /* Progressive disclosure: acoes aparecem apenas no hover ou foco por teclado */
    .row-actions {
      display: flex; align-items: center; gap: 2px;
      opacity: 0; pointer-events: none; transition: opacity 0.12s ease;
    }
    .disc-row:hover .row-actions, .disc-row:focus-within .row-actions,
    .lesson-row:hover .row-actions, .lesson-row:focus-within .row-actions {
      opacity: 1; pointer-events: auto;
    }
    .icon-btn {
      background: transparent; border: none; cursor: pointer; color: var(--text-muted);
      width: 22px; height: 22px; border-radius: 4px; font-size: 0.8rem; display: grid; place-items: center;
    }
    .icon-btn:hover { background: var(--bg-surface); color: var(--text-primary); }
    .icon-btn.danger:hover { background: var(--danger-soft); color: var(--danger); }

    .inline-form {
      background: var(--bg-surface); border: 1px solid var(--border-color); border-radius: var(--radius-md);
      padding: 10px; display: flex; flex-direction: column; gap: 8px; margin: 4px 0;
    }
    .inline-form.nested { margin-left: 14px; }
    .color-row { display: flex; align-items: center; gap: 6px; }
    .color-dot { width: 18px; height: 18px; border-radius: 50%; border: 2px solid transparent; cursor: pointer; }
    .color-dot.selected { border-color: var(--text-primary); transform: scale(1.1); }
    .form-actions { display: flex; gap: 6px; justify-content: flex-end; }
    .empty-state { font-size: 0.78rem; color: var(--text-muted); padding: 6px 8px; }
  `]
})
export class SidebarTreeComponent {
  @Input() activeView: string = 'home';
  @Input() disciplines: Discipline[] = [];
  @Input() lessons: Lesson[] = [];
  @Input() selectedDisciplineId: string | null = null;
  @Input() selectedLessonId: string | null = null;

  @Output() newSummary = new EventEmitter<void>();
  @Output() goHome = new EventEmitter<void>();
  @Output() goGraph = new EventEmitter<void>();
  @Output() selectAll = new EventEmitter<void>();
  @Output() selectDiscipline = new EventEmitter<string>();
  @Output() selectLesson = new EventEmitter<Lesson>();
  @Output() newLessonSummaryForDiscipline = new EventEmitter<Discipline>();
  @Output() createSummaryForLesson = new EventEmitter<Lesson>();
  @Output() saveDiscipline = new EventEmitter<{ id?: string; name: string; description: string; colorHex: string }>();
  @Output() deleteDiscipline = new EventEmitter<Discipline>();
  @Output() saveLesson = new EventEmitter<{ id?: string; disciplineId: string; title: string }>();
  @Output() deleteLesson = new EventEmitter<Lesson>();

  readonly palette = ['#14B8A6', '#3B82F6', '#A78BFA', '#F59E0B', '#F87171', '#34D399'];
  private readonly collapsedIds = signal<Set<string>>(new Set());

  readonly showDisciplineForm = signal(false);
  readonly editingDisciplineId = signal<string | null>(null);
  disciplineName = '';
  disciplineDesc = '';
  disciplineColor = '#14B8A6';

  readonly lessonFormDisciplineId = signal<string | null>(null);
  readonly editingLessonId = signal<string | null>(null);
  lessonTitle = '';

  totalSummariesCount(): number {
    return this.disciplines.reduce((sum, d) => sum + d.summaryCount, 0);
  }

  lessonsOf(disciplineId: string): Lesson[] {
    return this.lessons.filter(l => l.disciplineId === disciplineId);
  }

  isExpanded(disciplineId: string): boolean {
    return !this.collapsedIds().has(disciplineId);
  }

  toggleExpand(disciplineId: string): void {
    const next = new Set(this.collapsedIds());
    if (next.has(disciplineId)) {
      next.delete(disciplineId);
    } else {
      next.add(disciplineId);
    }
    this.collapsedIds.set(next);
  }

  openNewDisciplineForm(): void {
    this.editingDisciplineId.set(null);
    this.disciplineName = '';
    this.disciplineDesc = '';
    this.disciplineColor = this.palette[this.disciplines.length % this.palette.length];
    this.showDisciplineForm.set(true);
  }

  openEditDisciplineForm(disc: Discipline): void {
    this.editingDisciplineId.set(disc.id);
    this.disciplineName = disc.name;
    this.disciplineDesc = disc.description ?? '';
    this.disciplineColor = disc.colorHex;
    this.showDisciplineForm.set(true);
  }

  closeDisciplineForm(): void {
    this.showDisciplineForm.set(false);
    this.editingDisciplineId.set(null);
  }

  submitDiscipline(): void {
    if (!this.disciplineName.trim()) return;
    this.saveDiscipline.emit({
      id: this.editingDisciplineId() ?? undefined,
      name: this.disciplineName.trim(),
      description: this.disciplineDesc.trim(),
      colorHex: this.disciplineColor
    });
    this.closeDisciplineForm();
  }

  openEditLessonForm(lesson: Lesson): void {
    this.editingLessonId.set(lesson.id);
    this.lessonTitle = lesson.title;
    this.lessonFormDisciplineId.set(lesson.disciplineId);
  }

  closeLessonForm(): void {
    this.lessonFormDisciplineId.set(null);
    this.editingLessonId.set(null);
  }

  submitLesson(disciplineId: string): void {
    if (!this.lessonTitle.trim()) return;
    this.saveLesson.emit({
      id: this.editingLessonId() ?? undefined,
      disciplineId,
      title: this.lessonTitle.trim()
    });
    this.closeLessonForm();
  }
}
