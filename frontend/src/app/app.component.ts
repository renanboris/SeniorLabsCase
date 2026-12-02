import { Component, HostListener, OnInit, inject, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import {
  AiStatus,
  Discipline,
  KnowledgeGraph,
  Lesson,
  SearchParams,
  Summary,
  TagStat
} from './models/study.models';
import { ApiService } from './services/api.service';
import { ThemeService } from './services/theme.service';
import { HomeCommandComponent } from './components/home-command/home-command.component';
import { SidebarTreeComponent } from './components/sidebar-tree/sidebar-tree.component';
import { SummaryListComponent } from './components/summary-list/summary-list.component';
import { SummaryReaderComponent } from './components/summary-reader/summary-reader.component';
import { SummaryStudioComponent } from './components/summary-studio/summary-studio.component';
import { KnowledgeGraphComponent } from './components/knowledge-graph/knowledge-graph.component';
import { ConfirmDialogComponent } from './components/confirm-dialog/confirm-dialog.component';

type ActiveView = 'home' | 'list' | 'reader' | 'studio' | 'graph';

interface PendingConfirm {
  title: string;
  message: string;
  confirmLabel: string;
  action: () => void;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [
    CommonModule,
    HomeCommandComponent,
    SidebarTreeComponent,
    SummaryListComponent,
    SummaryReaderComponent,
    SummaryStudioComponent,
    KnowledgeGraphComponent,
    ConfirmDialogComponent
  ],
  templateUrl: './app.component.html',
  styleUrl: './app.component.css'
})
export class AppComponent implements OnInit {
  private readonly api = inject(ApiService);
  readonly themeService = inject(ThemeService);

  readonly activeView = signal<ActiveView>('home');
  readonly sidebarCollapsed = signal(false);
  readonly mobileSidebarOpen = signal(false);

  readonly disciplines = signal<Discipline[]>([]);
  readonly lessons = signal<Lesson[]>([]);
  readonly tags = signal<TagStat[]>([]);
  readonly summaries = signal<Summary[]>([]);
  readonly totalSummaries = signal(0);
  readonly totalPages = signal(0);
  readonly loadingList = signal(false);

  readonly selectedSummary = signal<Summary | null>(null);
  readonly editingSummary = signal<Summary | null>(null);
  readonly studioLessonId = signal<string | null>(null);
  readonly studioDisciplineName = signal<string | null>(null);
  readonly studioInitialTopic = signal<string | null>(null);
  readonly studioAutoRunTopic = signal(false);
  readonly studioInitialFile = signal<File | null>(null);
  readonly studioSessionKey = signal(0);

  readonly knowledgeGraph = signal<KnowledgeGraph | null>(null);
  readonly graphDisciplineFilter = signal<string | null>(null);
  readonly aiStatus = signal<AiStatus | null>(null);
  readonly pendingConfirm = signal<PendingConfirm | null>(null);

  readonly toast = signal<{ text: string; kind: 'success' | 'error' } | null>(null);

  readonly searchParams = signal<SearchParams>({
    q: '',
    disciplineId: null,
    lessonId: null,
    tags: [],
    sortBy: 'date',
    sortDir: 'desc',
    page: 0,
    size: 24
  });

  private searchDebounce: ReturnType<typeof setTimeout> | null = null;
  private toastTimer: ReturnType<typeof setTimeout> | null = null;

  ngOnInit(): void {
    this.loadCoreMetadata();
    this.loadSummaries();
    this.api.getAiStatus().subscribe({
      next: status => this.aiStatus.set(status),
      error: () => {}
    });
  }

  @HostListener('window:keydown.escape')
  onEscapeKey(): void {
    if (this.mobileSidebarOpen()) {
      this.mobileSidebarOpen.set(false);
    }
  }

  toggleSidebar(): void {
    if (typeof window !== 'undefined' && window.innerWidth <= 960) {
      this.mobileSidebarOpen.update(v => !v);
    } else {
      this.sidebarCollapsed.update(v => !v);
    }
  }

  loadCoreMetadata(): void {
    this.api.listDisciplines().subscribe({
      next: list => this.disciplines.set(list),
      error: () => this.showToast('Não foi possível conectar ao backend.', 'error')
    });
    this.api.listLessons().subscribe({
      next: list => this.lessons.set(list),
      error: () => {}
    });
    this.api.listTags().subscribe({
      next: list => this.tags.set(list),
      error: () => {}
    });
  }

  loadSummaries(): void {
    this.loadingList.set(true);
    this.api.searchSummaries(this.searchParams()).subscribe({
      next: page => {
        this.summaries.set(page.items);
        this.totalSummaries.set(page.totalItems);
        this.totalPages.set(page.totalPages);
        this.loadingList.set(false);
      },
      error: () => {
        this.loadingList.set(false);
        this.showToast('Erro ao consultar resumos.', 'error');
      }
    });
  }

  loadGraph(disciplineId: string | null = this.graphDisciplineFilter()): void {
    this.graphDisciplineFilter.set(disciplineId);
    this.api.getKnowledgeGraph(disciplineId).subscribe({
      next: graph => this.knowledgeGraph.set(graph),
      error: () => this.showToast('Erro ao carregar o Mapa de Conhecimento.', 'error')
    });
  }

  switchToHome(): void {
    this.activeView.set('home');
    this.selectedSummary.set(null);
    this.editingSummary.set(null);
    this.mobileSidebarOpen.set(false);
  }

  switchToList(): void {
    this.activeView.set('list');
    this.selectedSummary.set(null);
    this.editingSummary.set(null);
    this.mobileSidebarOpen.set(false);
  }

  switchToGraph(): void {
    this.activeView.set('graph');
    this.mobileSidebarOpen.set(false);
    this.loadGraph(this.searchParams().disciplineId ?? null);
  }

  openNewStudio(
    lessonId: string | null = null,
    topic: string | null = null,
    autoRunTopic = false,
    initialFile: File | null = null,
    disciplineName: string | null = null
  ): void {
    this.editingSummary.set(null);
    this.studioLessonId.set(lessonId);
    this.studioDisciplineName.set(disciplineName);
    this.studioInitialTopic.set(topic);
    this.studioAutoRunTopic.set(autoRunTopic);
    this.studioInitialFile.set(initialFile);
    this.studioSessionKey.update(k => k + 1);
    this.activeView.set('studio');
    this.mobileSidebarOpen.set(false);
  }

  onNewLessonSummaryForDiscipline(disc: Discipline): void {
    this.openNewStudio(null, null, false, null, disc.name);
  }

  onHomeGenerateTopic(topic: string): void {
    this.openNewStudio(null, topic, true, null);
  }

  onHomeUploadFile(file: File): void {
    this.openNewStudio(null, null, false, file);
  }

  onHomeSearch(query: string): void {
    this.searchParams.update(p => ({ ...p, q: query, sortBy: 'relevance', page: 0 }));
    this.switchToList();
    this.loadSummaries();
  }

  openSummaryReader(summary: Summary): void {
    this.selectedSummary.set(summary);
    this.activeView.set('reader');
    this.mobileSidebarOpen.set(false);
  }

  openSummaryById(summaryId: string): void {
    this.api.getSummary(summaryId).subscribe({
      next: s => this.openSummaryReader(s),
      error: () => this.showToast('Resumo não encontrado.', 'error')
    });
  }

  openEditSummary(summary: Summary): void {
    this.editingSummary.set(summary);
    this.studioLessonId.set(summary.lessonId);
    this.studioDisciplineName.set(null);
    this.studioInitialTopic.set(null);
    this.studioAutoRunTopic.set(false);
    this.studioInitialFile.set(null);
    this.studioSessionKey.update(k => k + 1);
    this.activeView.set('studio');
  }

  cancelStudio(): void {
    const editing = this.editingSummary();
    this.editingSummary.set(null);
    if (editing) {
      this.selectedSummary.set(editing);
      this.activeView.set('reader');
    } else {
      this.switchToHome();
    }
  }

  onSearchParamsChange(next: SearchParams): void {
    const queryChanged = next.q !== this.searchParams().q;
    this.searchParams.set(next);
    if (this.searchDebounce) clearTimeout(this.searchDebounce);
    if (queryChanged) {
      this.searchDebounce = setTimeout(() => this.loadSummaries(), 250);
    } else {
      this.loadSummaries();
    }
  }

  resetFilters(): void {
    this.searchParams.set({
      q: '',
      disciplineId: null,
      lessonId: null,
      tags: [],
      sortBy: 'date',
      sortDir: 'desc',
      page: 0,
      size: 24
    });
    this.loadSummaries();
  }

  onSelectAll(): void {
    this.searchParams.update(p => ({ ...p, disciplineId: null, lessonId: null, page: 0 }));
    this.switchToList();
    this.loadSummaries();
  }

  onSelectDiscipline(disciplineId: string): void {
    this.searchParams.update(p => ({ ...p, disciplineId, lessonId: null, page: 0 }));
    if (this.activeView() === 'graph') {
      this.loadGraph(disciplineId);
    } else {
      this.switchToList();
      this.loadSummaries();
    }
  }

  onSelectLesson(lesson: Lesson): void {
    this.mobileSidebarOpen.set(false);
    if (lesson.hasSummary && lesson.summaryId) {
      this.openSummaryById(lesson.summaryId);
    } else {
      this.searchParams.update(p => ({ ...p, disciplineId: lesson.disciplineId, lessonId: lesson.id, page: 0 }));
      this.openNewStudio(lesson.id);
    }
  }

  onCreateOrEditLessonSummary(lesson: Lesson): void {
    if (lesson.hasSummary && lesson.summaryId) {
      this.api.getSummary(lesson.summaryId).subscribe({
        next: s => this.openEditSummary(s),
        error: () => this.openNewStudio(lesson.id)
      });
    } else {
      this.openNewStudio(lesson.id);
    }
  }

  onSaveDiscipline(event: { id?: string; name: string; description: string; colorHex: string }): void {
    const req = { name: event.name, description: event.description || null, colorHex: event.colorHex };
    const call = event.id ? this.api.updateDiscipline(event.id, req) : this.api.createDiscipline(req);
    call.subscribe({
      next: () => {
        this.loadCoreMetadata();
        this.loadSummaries();
        this.showToast(event.id ? 'Disciplina atualizada.' : 'Disciplina criada.', 'success');
      },
      error: err => this.showToast(err?.error?.detail ?? 'Erro ao salvar disciplina.', 'error')
    });
  }

  onDeleteDiscipline(disc: Discipline): void {
    this.pendingConfirm.set({
      title: 'Excluir disciplina',
      message: `Deseja excluir "${disc.name}" e todas as suas aulas e resumos vinculados?`,
      confirmLabel: 'Excluir',
      action: () => {
        this.api.deleteDiscipline(disc.id).subscribe({
          next: () => {
            if (this.searchParams().disciplineId === disc.id) {
              this.searchParams.update(p => ({ ...p, disciplineId: null, lessonId: null }));
            }
            this.loadCoreMetadata();
            this.loadSummaries();
            this.switchToList();
            this.showToast('Disciplina excluída.', 'success');
          },
          error: () => this.showToast('Erro ao excluir disciplina.', 'error')
        });
      }
    });
  }

  onSaveLesson(event: { id?: string; disciplineId: string; title: string }): void {
    const existing = event.id ? this.lessons().find(l => l.id === event.id) : undefined;
    const req = {
      disciplineId: event.disciplineId,
      title: event.title,
      lessonOrder: existing?.lessonOrder ?? null,
      lessonDate: existing?.lessonDate ?? null
    };
    const call = event.id ? this.api.updateLesson(event.id, req) : this.api.createLesson(req);
    call.subscribe({
      next: () => {
        this.loadCoreMetadata();
        this.showToast(event.id ? 'Aula atualizada.' : 'Aula adicionada.', 'success');
      },
      error: err => this.showToast(err?.error?.detail ?? 'Erro ao salvar aula.', 'error')
    });
  }

  onDeleteLesson(lesson: Lesson): void {
    this.pendingConfirm.set({
      title: 'Excluir aula',
      message: `Deseja excluir "${lesson.title}" e o resumo vinculado a ela?`,
      confirmLabel: 'Excluir',
      action: () => {
        this.api.deleteLesson(lesson.id).subscribe({
          next: () => {
            this.loadCoreMetadata();
            this.loadSummaries();
            this.switchToList();
            this.showToast('Aula excluída.', 'success');
          },
          error: () => this.showToast('Erro ao excluir aula.', 'error')
        });
      }
    });
  }

  onSummarySaved(summary: Summary): void {
    this.loadCoreMetadata();
    this.loadSummaries();
    this.selectedSummary.set(summary);
    this.editingSummary.set(null);
    this.activeView.set('reader');
    this.showToast('Resumo salvo e vinculado à aula!', 'success');
  }

  onDeleteSummary(summary: Summary): void {
    this.pendingConfirm.set({
      title: 'Excluir resumo',
      message: `Deseja excluir o resumo "${summary.title}"?`,
      confirmLabel: 'Excluir',
      action: () => {
        this.api.deleteSummary(summary.id).subscribe({
          next: () => {
            this.loadCoreMetadata();
            this.loadSummaries();
            this.switchToList();
            this.showToast('Resumo excluído.', 'success');
          },
          error: () => this.showToast('Erro ao excluir resumo.', 'error')
        });
      }
    });
  }

  confirmPendingAction(): void {
    const pending = this.pendingConfirm();
    this.pendingConfirm.set(null);
    pending?.action();
  }

  cancelPendingAction(): void {
    this.pendingConfirm.set(null);
  }

  onTagClickFromReader(tag: string): void {
    this.searchParams.update(p => ({ ...p, tags: [tag], page: 0 }));
    this.switchToList();
    this.loadSummaries();
  }

  onSearchConceptFromGraph(concept: string): void {
    this.searchParams.update(p => ({ ...p, q: concept, sortBy: 'relevance', page: 0 }));
    this.switchToList();
    this.loadSummaries();
  }

  onGenerateConceptFromGraph(concept: string): void {
    this.openNewStudio(null, concept, true, null);
  }

  showToast(text: string, kind: 'success' | 'error'): void {
    this.toast.set({ text, kind });
    if (this.toastTimer) clearTimeout(this.toastTimer);
    this.toastTimer = setTimeout(() => this.toast.set(null), 4000);
  }
}
