import { TestBed } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { AppComponent } from './app.component';

describe('AppComponent', () => {
  beforeEach(async () => {
    localStorage.removeItem('studylab-theme');
    await TestBed.configureTestingModule({
      imports: [AppComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();
  });

  it('deve iniciar na Home minimalista estilo Grok em dark theme e carregar endpoints iniciais', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const httpMock = TestBed.inject(HttpTestingController);
    fixture.detectChanges();

    httpMock.expectOne('/api/v1/disciplines').flush([]);
    httpMock.expectOne('/api/v1/lessons').flush([]);
    httpMock.expectOne('/api/v1/tags').flush([]);
    httpMock.expectOne(req => req.url === '/api/v1/summaries').flush({
      items: [], totalItems: 0, page: 0, size: 24, totalPages: 0
    });
    httpMock.expectOne('/api/v1/ai/status').flush({
      mode: 'senior', provider: 'AZURE_OPEN_AI', model: 'gpt-4o-mini',
      seniorCredentialsConfigured: true, rateLimitCapacity: 20, rateLimitRefillMinutes: 15
    });

    fixture.detectChanges();
    const component = fixture.componentInstance;
    const compiled = fixture.nativeElement as HTMLElement;

    expect(component.activeView()).toBe('home');
    expect(component.themeService.theme()).toBe('dark');
    expect(compiled.querySelector('.hero-title')?.textContent).toContain('O que vamos estudar hoje?');
    httpMock.verify();
  });

  it('deve alternar entre Dark e Light theme corretamente', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    expect(component.themeService.theme()).toBe('dark');

    component.themeService.toggle();
    expect(component.themeService.theme()).toBe('light');
    expect(document.documentElement.getAttribute('data-theme')).toBe('light');
  });

  it('deve alternar para o Estudio e incrementar sessionKey ao acionar openNewStudio', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    const beforeKey = component.studioSessionKey();
    component.openNewStudio(null, 'Derivadas', true);

    expect(component.activeView()).toBe('studio');
    expect(component.studioInitialTopic()).toBe('Derivadas');
    expect(component.studioAutoRunTopic()).toBeTrue();
    expect(component.studioSessionKey()).toBe(beforeKey + 1);
  });

  it('deve abrir dialogo acessivel de confirmacao ao solicitar exclusao de disciplina', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const component = fixture.componentInstance;
    component.onDeleteDiscipline({
      id: 'd1', name: 'Matemática', description: null, colorHex: '#14B8A6',
      lessonCount: 1, summaryCount: 0, createdAt: '', updatedAt: ''
    });

    expect(component.pendingConfirm()).not.toBeNull();
    expect(component.pendingConfirm()?.title).toBe('Excluir disciplina');
    component.cancelPendingAction();
    expect(component.pendingConfirm()).toBeNull();
  });

  it('deve preservar lessonDate e lessonOrder ao renomear uma aula existente', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const httpMock = TestBed.inject(HttpTestingController);
    const component = fixture.componentInstance;

    component.lessons.set([{
      id: 'l1',
      disciplineId: 'd1',
      disciplineName: 'Matemática',
      disciplineColorHex: '#0D9488',
      title: 'Aula 01 — Original',
      lessonOrder: 3,
      lessonDate: '2026-11-20',
      hasSummary: false,
      summaryId: null,
      createdAt: '',
      updatedAt: ''
    }]);

    component.onSaveLesson({ id: 'l1', disciplineId: 'd1', title: 'Aula 01 — Renomeada' });

    const req = httpMock.expectOne('/api/v1/lessons/l1');
    expect(req.request.method).toBe('PUT');
    expect(req.request.body).toEqual({
      disciplineId: 'd1',
      title: 'Aula 01 — Renomeada',
      lessonOrder: 3,
      lessonDate: '2026-11-20'
    });
    req.flush({ ...component.lessons()[0], title: 'Aula 01 — Renomeada' });

    // Descarta o recarregamento disparado no next
    httpMock.expectOne('/api/v1/disciplines').flush([]);
    httpMock.expectOne('/api/v1/lessons').flush([]);
    httpMock.expectOne('/api/v1/tags').flush([]);
    httpMock.verify();
  });
});
