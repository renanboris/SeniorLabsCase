import { SimpleChange } from '@angular/core';
import { TestBed, fakeAsync, tick } from '@angular/core/testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { SummaryStudioComponent } from './summary-studio.component';
import { Lesson } from '../../models/study.models';

describe('SummaryStudioComponent', () => {
  let httpMock: HttpTestingController;

  const emptyLesson: Lesson = {
    id: 'lesson-1',
    disciplineId: 'disc-1',
    disciplineName: 'Física',
    disciplineColorHex: '#2563EB',
    title: 'Aula 01 — Cinemática',
    lessonOrder: 1,
    lessonDate: '2026-11-25',
    hasSummary: false,
    summaryId: null,
    createdAt: '',
    updatedAt: ''
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [SummaryStudioComponent],
      providers: [provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
  });

  it('deve manter a aula pré-selecionada ao reabrir o Estúdio para a mesma aula (sessionKey)', () => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    comp.lessons = [emptyLesson];
    comp.preselectedLessonId = emptyLesson.id;
    comp.sessionKey = 1;
    comp.ngOnChanges({
      preselectedLessonId: new SimpleChange(null, emptyLesson.id, true),
      sessionKey: new SimpleChange(0, 1, true)
    });

    expect(comp.selectedLessonId).toBe(emptyLesson.id);
    expect(comp.useExistingLesson()).toBeTrue();

    // Simula reabrir o Estúdio para a MESMA aula (apenas sessionKey muda)
    comp.sessionKey = 2;
    comp.ngOnChanges({
      sessionKey: new SimpleChange(1, 2, false)
    });

    expect(comp.selectedLessonId).toBe(emptyLesson.id);
    expect(comp.useExistingLesson()).toBeTrue();
  });

  it('deve marcar o job como FAILED quando o polling falhar por erro de rede', fakeAsync(() => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    comp.topicInput = 'Leis de Newton';
    comp.triggerGenerateByTopic();

    const startReq = httpMock.expectOne('/api/v1/ai/jobs/generate-topic');
    startReq.flush({
      id: 'job-123',
      lessonId: null,
      mode: 'TOPIC_GENERATION',
      status: 'PROCESSING',
      progressPct: 35,
      stageLabel: 'Gerando...',
      strategy: null,
      suggestedTitle: null,
      resultMarkdown: null,
      suggestedTags: [],
      extractedConcepts: [],
      extractedRelations: [],
      promptTokens: 0,
      replyTokens: 0,
      latencyMs: 0,
      aiModel: null,
      errorMessage: null,
      createdAt: '',
      completedAt: null
    });

    tick(500);
    const pollReq = httpMock.expectOne('/api/v1/ai/jobs/job-123');
    pollReq.error(new ProgressEvent('network-error'));

    expect(comp.aiRunning()).toBeFalse();
    expect(comp.activeJob()?.status).toBe('FAILED');
    expect(comp.activeJob()?.errorMessage).toContain('conexão');
  }));

  it('deve reaproveitar disciplina e aula criadas em caso de retry ao salvar resumo', async () => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    comp.disciplines = [];
    comp.lessons = [];
    comp.quickDisciplineName = 'Biologia';
    comp.quickLessonTitle = 'Aula 01 — Genética';
    comp.title = 'Introdução à Genética';
    comp.content = '## Visão Geral\nConteúdo didático.';

    // 1a tentativa: disciplina e aula criam, resumo falha com 500
    const firstAttempt = comp.submitSummary();

    await Promise.resolve();
    const discReq = httpMock.expectOne('/api/v1/disciplines');
    discReq.flush({ id: 'd-bio', name: 'Biologia', description: null, colorHex: '#14B8A6', lessonCount: 0, summaryCount: 0, createdAt: '', updatedAt: '' });

    await Promise.resolve();
    const lessonReq = httpMock.expectOne('/api/v1/lessons');
    lessonReq.flush({ ...emptyLesson, id: 'l-gen', disciplineId: 'd-bio', disciplineName: 'Biologia', title: 'Aula 01 — Genética' });

    await Promise.resolve();
    const sumFailReq = httpMock.expectOne('/api/v1/summaries');
    sumFailReq.flush({ detail: 'Erro temporário' }, { status: 500, statusText: 'Server Error' });

    await firstAttempt;
    expect(comp.saveError()).toBe('Erro temporário');

    // 2a tentativa: NAO deve recriar disciplina nem aula, vai direto para POST /summaries
    const secondAttempt = comp.submitSummary();
    await Promise.resolve();
    const sumOkReq = httpMock.expectOne('/api/v1/summaries');
    expect(sumOkReq.request.body.lessonId).toBe('l-gen');
    sumOkReq.flush({
      id: 's-1', lessonId: 'l-gen', lessonTitle: 'Aula 01 — Genética',
      disciplineId: 'd-bio', disciplineName: 'Biologia', disciplineColorHex: '#14B8A6',
      title: comp.title, content: comp.content, snippet: '', tags: [], sourceType: 'MANUAL',
      sourceFilename: null, wordCount: 5, charCount: 30, readingMinutes: 1,
      promptTokens: null, replyTokens: null, aiModel: null, relevanceScore: null, createdAt: '', updatedAt: ''
    });

    await secondAttempt;
    expect(comp.saveError()).toBeNull();
  });

  it('deve navegar pelo Wizard no modo Manual (Etapa 1 -> 2 -> 3 e volta)', () => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    expect(comp.wizardStep()).toBe(1);
    comp.selectManualAndAdvance();
    expect(comp.activeTab()).toBe('manual');
    expect(comp.wizardStep()).toBe(2);
    expect(comp.slideDirection()).toBe('forward');
    expect(comp.canEnterStep3()).toBeFalse();

    comp.quickDisciplineName = 'Física';
    comp.quickLessonTitle = 'Aula 02 — Dinâmica';
    expect(comp.isStep2Valid()).toBeTrue();

    comp.advanceFromStep2();
    expect(comp.wizardStep()).toBe(3);
    expect(comp.title).toBe('Aula 02 — Dinâmica');

    comp.goToStep(2);
    expect(comp.wizardStep()).toBe(2);
    expect(comp.slideDirection()).toBe('back');
  });

  it('deve sugerir nome da aula a partir do tema e avançar automaticamente para Etapa 3 ao concluir IA', fakeAsync(() => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    comp.preselectedDisciplineName = 'Física';
    comp.sessionKey = 1;
    comp.ngOnChanges({
      preselectedDisciplineName: new SimpleChange(null, 'Física', true),
      sessionKey: new SimpleChange(0, 1, true)
    });

    comp.selectTab('topic');
    comp.topicInput = 'Termodinâmica';
    comp.advanceFromStep1();

    expect(comp.wizardStep()).toBe(2);
    expect(comp.quickDisciplineName).toBe('Física');
    expect(comp.quickLessonTitle).toBe('Termodinâmica');

    comp.advanceFromStep2();
    const startReq = httpMock.expectOne('/api/v1/ai/jobs/generate-topic');
    startReq.flush({
      id: 'job-wizard',
      lessonId: null,
      mode: 'TOPIC_GENERATION',
      status: 'PROCESSING',
      progressPct: 40,
      stageLabel: 'Gerando resumo...',
      strategy: 'SINGLE_SHOT',
      suggestedTitle: null,
      resultMarkdown: null,
      suggestedTags: [],
      extractedConcepts: [],
      extractedRelations: [],
      promptTokens: 0,
      replyTokens: 0,
      latencyMs: 0,
      aiModel: null,
      errorMessage: null,
      createdAt: '',
      completedAt: null
    });

    tick(500);
    const pollReq = httpMock.expectOne('/api/v1/ai/jobs/job-wizard');
    pollReq.flush({
      id: 'job-wizard',
      lessonId: null,
      mode: 'TOPIC_GENERATION',
      status: 'COMPLETED',
      progressPct: 100,
      stageLabel: 'Resumo pronto',
      strategy: 'SINGLE_SHOT',
      suggestedTitle: 'Leis da Termodinâmica',
      resultMarkdown: '## Visão Geral\nEnergia e entropia.',
      suggestedTags: ['termodinâmica', 'física'],
      extractedConcepts: ['Entropia'],
      extractedRelations: [],
      promptTokens: 120,
      replyTokens: 280,
      latencyMs: 1800,
      aiModel: 'gpt-4o-mini',
      errorMessage: null,
      createdAt: '',
      completedAt: '2026-12-01T21:00:00Z'
    });

    expect(comp.wizardStep()).toBe(3);
    expect(comp.title).toBe('Leis da Termodinâmica');
    expect(comp.content).toContain('Entropia'.toLowerCase());
    expect(comp.tags()).toEqual(['termodinâmica', 'física']);
    expect(comp.isGeneratedUpToDate()).toBeTrue();
  }));

  it('deve abrir direto na Etapa 2 ao vir da Home com autoRunTopic ativo', () => {
    const fixture = TestBed.createComponent(SummaryStudioComponent);
    const comp = fixture.componentInstance;

    comp.initialTopic = 'Vetores no Plano';
    comp.autoRunTopic = true;
    comp.sessionKey = 1;
    comp.ngOnChanges({
      initialTopic: new SimpleChange(null, 'Vetores no Plano', true),
      autoRunTopic: new SimpleChange(false, true, true),
      sessionKey: new SimpleChange(0, 1, true)
    });

    const startReq = httpMock.expectOne('/api/v1/ai/jobs/generate-topic');
    startReq.flush({
      id: 'job-home',
      lessonId: null,
      mode: 'TOPIC_GENERATION',
      status: 'PROCESSING',
      progressPct: 20,
      stageLabel: 'Iniciando...',
      strategy: null,
      suggestedTitle: null,
      resultMarkdown: null,
      suggestedTags: [],
      extractedConcepts: [],
      extractedRelations: [],
      promptTokens: 0,
      replyTokens: 0,
      latencyMs: 0,
      aiModel: null,
      errorMessage: null,
      createdAt: '',
      completedAt: null
    });

    expect(comp.wizardStep()).toBe(2);
    expect(comp.activeTab()).toBe('topic');
    expect(comp.quickLessonTitle).toBe('Vetores no Plano');
    expect(comp.aiRunning()).toBeTrue();

    // Limpa timer pendente do polling ao destruir componente
    comp.ngOnDestroy();
    httpMock.expectOne('/api/v1/ai/jobs/job-home/cancel').flush({});
  });
});
