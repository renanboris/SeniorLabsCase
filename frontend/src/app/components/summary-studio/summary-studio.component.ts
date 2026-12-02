import {
  Component,
  EventEmitter,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  SimpleChanges,
  inject,
  signal
} from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import {
  AiJob,
  ConceptRelation,
  Discipline,
  ExtractedTextResponse,
  Lesson,
  Summary,
  SummaryUpdateRequest,
  SummaryUpsertRequest
} from '../../models/study.models';
import { ApiService } from '../../services/api.service';
import { MarkdownService } from '../../services/markdown.service';

type StudioTab = 'file' | 'topic' | 'manual';
type WizardStep = 1 | 2 | 3;

@Component({
  selector: 'app-summary-studio',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="studio-shell" aria-labelledby="studio-heading">
      <div class="studio-header">
        <h1 id="studio-heading" class="studio-title">
          {{ editingSummary ? 'Editar resumo' : 'Novo resumo' }}
        </h1>
        <div class="header-actions">
          @if (editingSummary) {
            <button
              type="button"
              class="btn btn-secondary btn-sm"
              (click)="aiAssistantExpanded.set(!aiAssistantExpanded())">
              {{ aiAssistantExpanded() ? 'Ocultar IA' : '✦ Regerar com IA' }}
            </button>
          }
          <button type="button" class="btn btn-ghost btn-sm" (click)="cancel.emit()">
            ← Voltar
          </button>
        </div>
      </div>

      <!-- Stepper limpo direto no canvas (apenas no fluxo de criacao) -->
      @if (!editingSummary) {
        <nav class="wizard-stepper" aria-label="Etapas do cadastro de resumo">
          <button
            type="button"
            class="step-item"
            [class.active]="wizardStep() === 1"
            [class.completed]="wizardStep() > 1"
            [attr.aria-current]="wizardStep() === 1 ? 'step' : null"
            (click)="goToStep(1)">
            <span class="step-num">{{ wizardStep() > 1 ? '✓' : '1' }}</span>
            <span>Origem</span>
          </button>

          <span class="step-connector" [class.filled]="wizardStep() > 1" aria-hidden="true"></span>

          <button
            type="button"
            class="step-item"
            [class.active]="wizardStep() === 2"
            [class.completed]="wizardStep() > 2"
            [disabled]="!canEnterStep2()"
            [attr.aria-current]="wizardStep() === 2 ? 'step' : null"
            (click)="goToStep(2)">
            <span class="step-num">{{ wizardStep() > 2 ? '✓' : '2' }}</span>
            <span>Disciplina e Aula</span>
          </button>

          <span class="step-connector" [class.filled]="wizardStep() > 2" aria-hidden="true"></span>

          <button
            type="button"
            class="step-item"
            [class.active]="wizardStep() === 3"
            [disabled]="!canEnterStep3()"
            [attr.aria-current]="wizardStep() === 3 ? 'step' : null"
            (click)="goToStep(3)">
            <span class="step-num">3</span>
            <span>Resumo</span>
          </button>
        </nav>
      }

      <!-- Banner exibido apenas durante processamento, erro ou cancelamento -->
      @if (activeJob(); as job) {
        @if (job.status !== 'COMPLETED') {
          <div
            class="job-banner"
            [class.failed]="job.status === 'FAILED'"
            role="status"
            aria-live="polite">
            <div class="job-top">
              <span class="job-stage">
                @if (job.status === 'PENDING' || job.status === 'PROCESSING') {
                  ⏳ {{ job.stageLabel }} ({{ job.progressPct }}%)
                } @else if (job.status === 'CANCELLED') {
                  ✕ Geração cancelada.
                } @else {
                  ⚠ {{ job.errorMessage || 'Falha ao gerar resumo com IA.' }}
                }
              </span>

              @if (job.status === 'PENDING' || job.status === 'PROCESSING') {
                <button type="button" class="btn btn-ghost btn-sm" (click)="cancelActiveJob()">Cancelar</button>
              }
            </div>

            @if (job.status === 'PENDING' || job.status === 'PROCESSING') {
              <div class="progress-track" role="progressbar" [attr.aria-valuenow]="job.progressPct" aria-valuemin="0" aria-valuemax="100">
                <div class="progress-fill" [style.width.%]="job.progressPct"></div>
              </div>
            }
          </div>
        }
      }

      <!-- ================================================================ -->
      <!-- MODO CRIACAO: WIZARD / CARROSSEL EM 3 ETAPAS (ESTILO GROK)       -->
      <!-- ================================================================ -->
      @if (!editingSummary) {
        <div class="wizard-stage">
          <!-- ETAPA 1: Origem (Arquivo + IA | Por Tema | Manual) -->
          @if (wizardStep() === 1) {
            <div class="wizard-pane" [class.slide-forward]="slideDirection() === 'forward'" [class.slide-back]="slideDirection() === 'back'">
              <div class="mode-cards" role="tablist" aria-label="Modo de criação do resumo">
                <button
                  id="tab-file"
                  type="button"
                  role="tab"
                  class="mode-card"
                  aria-controls="panel-file"
                  [attr.aria-selected]="activeTab() === 'file'"
                  [class.active]="activeTab() === 'file'"
                  (click)="selectTab('file')">
                  <span class="mc-title">Arquivo + IA</span>
                  <span class="mc-sub">Envie PDF, DOCX ou TXT e revise o texto extraído</span>
                </button>

                <button
                  id="tab-topic"
                  type="button"
                  role="tab"
                  class="mode-card"
                  aria-controls="panel-topic"
                  [attr.aria-selected]="activeTab() === 'topic'"
                  [class.active]="activeTab() === 'topic'"
                  (click)="selectTab('topic')">
                  <span class="mc-title">✦ Por Tema</span>
                  <span class="mc-sub">Informe um tópico para o Assistente IA sintetizar</span>
                </button>

                <button
                  id="tab-manual"
                  type="button"
                  role="tab"
                  class="mode-card"
                  aria-controls="panel-manual"
                  [attr.aria-selected]="activeTab() === 'manual'"
                  [class.active]="activeTab() === 'manual'"
                  (click)="selectManualAndAdvance()">
                  <span class="mc-title">Manual</span>
                  <span class="mc-sub">Escreva seu próprio resumo em Markdown</span>
                </button>
              </div>

              @if (activeTab() === 'file') {
                <div id="panel-file" class="surface-panel" role="tabpanel" aria-labelledby="tab-file">
                  <div
                    class="dropzone"
                    [class.dragging]="isDragging()"
                    (dragover)="onDragOver($event)"
                    (dragleave)="isDragging.set(false)"
                    (drop)="onDrop($event)">
                    <input
                      #fileInput
                      id="file-upload"
                      type="file"
                      accept=".pdf,.docx,.txt,.md"
                      class="sr-only"
                      (change)="onFileSelected($event)" />
                    <p class="drop-title">Arraste um <strong>PDF, DOCX ou TXT</strong> aqui</p>
                    <p class="drop-hint">Extração no backend via Apache Tika (até 25 MB / 100 páginas)</p>
                    <button type="button" class="btn btn-secondary btn-sm" (click)="fileInput.click()" [disabled]="extracting()">
                      {{ extracting() ? 'Extraindo texto...' : (extracted() ? 'Trocar arquivo' : 'Selecionar arquivo') }}
                    </button>
                  </div>

                  @if (extractionError()) {
                    <div class="alert alert-danger" role="alert">{{ extractionError() }}</div>
                  }

                  @if (extracted(); as ext) {
                    <div class="preview-box">
                      <div class="preview-header">
                        <div>
                          <strong>Pré-visualização:</strong> {{ ext.filename }}
                          <span class="preview-stats">{{ ext.wordCount }} palavras · {{ ext.estimatedPages }} pág.</span>
                        </div>
                        <span class="strategy-pill" [class.map-reduce]="ext.recommendedStrategy === 'MAP_REDUCE_PARALLEL'">
                          {{ ext.recommendedStrategy === 'MAP_REDUCE_PARALLEL' ? 'Map-Reduce Paralelo' : 'Single-Shot' }}
                        </span>
                      </div>

                      <label for="extracted-preview" class="sr-only">Texto extraído editável antes de resumir</label>
                      <textarea
                        id="extracted-preview"
                        class="textarea field-input preview-textarea"
                        rows="7"
                        [(ngModel)]="extractedTextEditable">
                      </textarea>
                    </div>
                  }
                </div>
              }

              @if (activeTab() === 'topic') {
                <div id="panel-topic" class="surface-panel" role="tabpanel" aria-labelledby="tab-topic">
                  <div class="field">
                    <label for="topic-input">Qual tema deseja estudar?</label>
                    <input
                      id="topic-input"
                      type="text"
                      class="input field-input"
                      [(ngModel)]="topicInput"
                      (keydown.enter)="advanceFromStep1()"
                      placeholder="Ex.: Leis de Newton, Funções Quadráticas, Índices GIN..."
                      maxlength="300" />
                  </div>
                </div>
              }

              @if (activeTab() === 'manual') {
                <div id="panel-manual" class="surface-panel manual-hint-panel" role="tabpanel" aria-labelledby="tab-manual">
                  <p class="drop-hint">Criação manual selecionada — avance para definir a disciplina e a aula.</p>
                </div>
              }

              <div class="wizard-footer">
                <button type="button" class="btn btn-ghost" (click)="cancel.emit()">Cancelar</button>
                <button
                  type="button"
                  class="btn btn-primary"
                  [disabled]="!canEnterStep2()"
                  (click)="advanceFromStep1()">
                  Continuar →
                </button>
              </div>
            </div>
          }

          <!-- ETAPA 2: Disciplina e Nome da Aula -->
          @if (wizardStep() === 2) {
            <div class="wizard-pane" [class.slide-forward]="slideDirection() === 'forward'" [class.slide-back]="slideDirection() === 'back'">
              <div class="origin-recap">
                <span class="recap-badge">{{ originBadgeLabel() }}</span>
                <span class="recap-text">{{ originSummaryText() }}</span>
                @if (activeJob(); as job) {
                  @if (job.status === 'COMPLETED' && isGeneratedUpToDate()) {
                    <span class="recap-ready">✓ Pronto · {{ (job.latencyMs / 1000) | number:'1.1-1' }}s</span>
                  }
                }
                <button type="button" class="link-toggle" (click)="goToStep(1)">Alterar</button>
              </div>

              <div class="surface-panel">
                <div class="lesson-box-head">
                  <span class="box-label">Disciplina e Aula *</span>
                  @if (availableLessons().length > 0) {
                    <button
                      type="button"
                      class="link-toggle"
                      (click)="toggleLessonPickMode()">
                      {{ useExistingLesson() ? '+ Criar nova aula' : 'Vincular a aula existente sem resumo (' + availableLessons().length + ')' }}
                    </button>
                  }
                </div>

                @if (!useExistingLesson() || availableLessons().length === 0) {
                  <div class="quick-create-grid">
                    <div class="field">
                      <label for="quick-disc">Disciplina</label>
                      <input
                        id="quick-disc"
                        type="text"
                        class="input field-input"
                        list="existing-disciplines"
                        [(ngModel)]="quickDisciplineName"
                        placeholder="Ex.: Física, Matemática..."
                        maxlength="120" />
                      <datalist id="existing-disciplines">
                        @for (d of disciplines; track d.id) {
                          <option [value]="d.name"></option>
                        }
                      </datalist>
                    </div>
                    <div class="field">
                      <label for="quick-lesson">Nome da aula</label>
                      <input
                        id="quick-lesson"
                        type="text"
                        class="input field-input"
                        [(ngModel)]="quickLessonTitle"
                        (keydown.enter)="advanceFromStep2()"
                        placeholder="Ex.: Aula 01 — Leis de Newton"
                        maxlength="180" />
                    </div>
                  </div>
                } @else {
                  <div class="field">
                    <label for="studio-lesson" class="sr-only">Selecionar aula sem resumo</label>
                    <select
                      id="studio-lesson"
                      class="select field-input"
                      [(ngModel)]="selectedLessonId">
                      <option value="">Selecione uma aula disponível...</option>
                      @for (d of disciplinesWithAvailableLessons(); track d.id) {
                        <optgroup [label]="d.name">
                          @for (l of availableLessonsByDiscipline(d.id); track l.id) {
                            <option [value]="l.id">{{ l.title }}</option>
                          }
                        </optgroup>
                      }
                    </select>
                  </div>
                }
              </div>

              <div class="wizard-footer">
                <button type="button" class="btn btn-ghost" (click)="goToStep(1)">← Voltar etapa</button>

                <div class="footer-right">
                  @if (activeTab() === 'manual') {
                    <button
                      type="button"
                      class="btn btn-primary"
                      [disabled]="!isStep2Valid()"
                      (click)="advanceFromStep2()">
                      Continuar para o resumo →
                    </button>
                  } @else if (aiRunning()) {
                    <button type="button" class="btn btn-ai" disabled>
                      ⏳ Gerando resumo...
                    </button>
                  } @else if (isGeneratedUpToDate()) {
                    <button
                      type="button"
                      class="btn btn-secondary btn-sm"
                      [disabled]="!isStep2Valid()"
                      (click)="runAiForCurrentOrigin()">
                      ✦ Regerar
                    </button>
                    <button
                      type="button"
                      class="btn btn-primary"
                      [disabled]="!isStep2Valid()"
                      (click)="goToStep(3)">
                      Revisar resumo →
                    </button>
                  } @else {
                    <button
                      type="button"
                      class="btn btn-ai"
                      [disabled]="!isStep2Valid()"
                      (click)="advanceFromStep2()">
                      ✦ Gerar resumo com IA →
                    </button>
                  }
                </div>
              </div>
            </div>
          }

          <!-- ETAPA 3: Documento limpo (estilo Notion / Grok Canvas) -->
          @if (wizardStep() === 3) {
            <div class="wizard-pane" [class.slide-forward]="slideDirection() === 'forward'" [class.slide-back]="slideDirection() === 'back'">
              <div class="doc-toolbar">
                <div class="doc-meta-left">
                  <button
                    type="button"
                    class="context-crumb"
                    title="Clique para alterar disciplina ou aula"
                    (click)="goToStep(2)">
                    <span class="ctx-disc">{{ resolvedDisciplineLabel() }}</span>
                    <span class="ctx-sep" aria-hidden="true">/</span>
                    <span class="ctx-lesson">{{ resolvedLessonLabel() }}</span>
                    <span class="ctx-edit-hint" aria-hidden="true">✎</span>
                  </button>

                  @if (activeJob(); as job) {
                    @if (job.status === 'COMPLETED') {
                      <span class="telemetry-caption" title="Tempo de geração e tokens usados">
                        · {{ (job.latencyMs / 1000) | number:'1.1-1' }}s · {{ job.promptTokens + job.replyTokens }} tokens
                      </span>
                    }
                  }
                </div>

                <div class="doc-toolbar-right">
                  @if (activeTab() !== 'manual') {
                    <button
                      type="button"
                      class="btn btn-secondary btn-sm"
                      [disabled]="aiRunning()"
                      (click)="runAiForCurrentOrigin()">
                      ✦ Regerar
                    </button>
                  }
                  <div class="view-switch" role="group" aria-label="Modo de exibição do conteúdo">
                    <button
                      type="button"
                      class="vs-opt"
                      [class.active]="!previewMarkdown()"
                      [attr.aria-pressed]="!previewMarkdown()"
                      (click)="previewMarkdown.set(false)">
                      Editar
                    </button>
                    <button
                      type="button"
                      class="vs-opt"
                      [class.active]="previewMarkdown()"
                      [attr.aria-pressed]="previewMarkdown()"
                      (click)="previewMarkdown.set(true)">
                      Visualizar
                    </button>
                  </div>
                </div>
              </div>

              <div class="doc-canvas">
                <label for="summary-title" class="sr-only">Título do resumo</label>
                <input
                  id="summary-title"
                  type="text"
                  class="doc-title-input"
                  [(ngModel)]="title"
                  placeholder="Título do resumo..."
                  maxlength="200" />

                <label for="summary-content" class="sr-only">Conteúdo do resumo em Markdown</label>
                @if (!previewMarkdown()) {
                  <textarea
                    id="summary-content"
                    class="doc-textarea"
                    rows="12"
                    [(ngModel)]="content"
                    placeholder="Escreva ou revise o resumo em Markdown..."></textarea>
                } @else {
                  <div class="doc-preview markdown-body" [innerHTML]="markdown.renderMarkdown(content)"></div>
                }
              </div>

              <div class="tags-bar">
                <label for="tag-input" class="tags-label">Tags</label>
                <div class="tags-editor">
                  @for (tag of tags(); track tag) {
                    <span class="tag-pill">
                      #{{ tag }}
                      <button type="button" class="tag-remove" [attr.aria-label]="'Remover tag ' + tag" (click)="removeTag(tag)">×</button>
                    </span>
                  }
                  <input
                    id="tag-input"
                    type="text"
                    class="tag-inline-input"
                    [(ngModel)]="tagDraft"
                    (keydown.enter)="addTagFromDraft($event)"
                    (keydown.,)="addTagFromDraft($event)"
                    placeholder="Adicionar tag e pressionar Enter..." />
                </div>
              </div>

              @if (extractedConcepts().length) {
                <div class="graph-preview-pill">
                  <strong>Grafo:</strong> {{ extractedConcepts().length }} conceitos e {{ extractedRelations().length }} conexões serão vinculados ({{ extractedConcepts().join(', ') }}).
                </div>
              }

              @if (saveError()) {
                <div class="alert alert-danger" role="alert">{{ saveError() }}</div>
              }

              <div class="wizard-footer">
                <button type="button" class="btn btn-ghost" (click)="goToStep(2)">← Voltar etapa</button>
                <button
                  type="button"
                  class="btn btn-primary"
                  [disabled]="saving() || !canSave()"
                  (click)="submitSummary()">
                  {{ saving() ? 'Salvando...' : 'Salvar resumo' }}
                </button>
              </div>
            </div>
          }
        </div>
      } @else {
        <!-- ================================================================ -->
        <!-- MODO EDICAO: DOCUMENTO DIRETO SEM WIZARD                         -->
        <!-- ================================================================ -->
        @if (aiAssistantExpanded()) {
          <div class="tabs-bar" role="tablist" aria-label="Modo de regeração com IA">
            <button
              id="tab-file"
              type="button"
              role="tab"
              class="tab-btn"
              aria-controls="panel-file"
              [attr.aria-selected]="activeTab() === 'file'"
              [class.active]="activeTab() === 'file'"
              (click)="selectTab('file')">
              Arquivo + IA
            </button>
            <button
              id="tab-topic"
              type="button"
              role="tab"
              class="tab-btn"
              aria-controls="panel-topic"
              [attr.aria-selected]="activeTab() === 'topic'"
              [class.active]="activeTab() === 'topic'"
              (click)="selectTab('topic')">
              ✦ Por Tema
            </button>
          </div>

          @if (activeTab() === 'file') {
            <div id="panel-file" class="surface-panel" role="tabpanel" aria-labelledby="tab-file">
              <div
                class="dropzone"
                [class.dragging]="isDragging()"
                (dragover)="onDragOver($event)"
                (dragleave)="isDragging.set(false)"
                (drop)="onDrop($event)">
                <input
                  #editFileInput
                  id="edit-file-upload"
                  type="file"
                  accept=".pdf,.docx,.txt,.md"
                  class="sr-only"
                  (change)="onFileSelected($event)" />
                <p class="drop-title">Arraste um <strong>PDF, DOCX ou TXT</strong> aqui</p>
                <p class="drop-hint">Extração no backend via Apache Tika (até 25 MB / 100 páginas)</p>
                <button type="button" class="btn btn-secondary btn-sm" (click)="editFileInput.click()" [disabled]="extracting()">
                  {{ extracting() ? 'Extraindo texto...' : 'Selecionar arquivo' }}
                </button>
              </div>

              @if (extractionError()) {
                <div class="alert alert-danger" role="alert">{{ extractionError() }}</div>
              }

              @if (extracted(); as ext) {
                <div class="preview-box">
                  <div class="preview-header">
                    <div>
                      <strong>Pré-visualização:</strong> {{ ext.filename }}
                      <span class="preview-stats">{{ ext.wordCount }} palavras · {{ ext.estimatedPages }} pág.</span>
                    </div>
                    <span class="strategy-pill" [class.map-reduce]="ext.recommendedStrategy === 'MAP_REDUCE_PARALLEL'">
                      {{ ext.recommendedStrategy === 'MAP_REDUCE_PARALLEL' ? 'Map-Reduce Paralelo' : 'Single-Shot' }}
                    </span>
                  </div>

                  <label for="edit-extracted-preview" class="sr-only">Texto extraído editável antes de resumir</label>
                  <textarea
                    id="edit-extracted-preview"
                    class="textarea field-input preview-textarea"
                    rows="6"
                    [(ngModel)]="extractedTextEditable">
                  </textarea>

                  <div class="ai-trigger-row">
                    <button
                      type="button"
                      class="btn btn-ai"
                      [disabled]="aiRunning() || extractedTextEditable.trim().length < 30"
                      (click)="triggerSummarizeFromFile()">
                      ✦ Resumir com Assistente IA
                    </button>
                  </div>
                </div>
              }
            </div>
          }

          @if (activeTab() === 'topic') {
            <div id="panel-topic" class="surface-panel" role="tabpanel" aria-labelledby="tab-topic">
              <div class="topic-row">
                <div class="field flex-1">
                  <label for="edit-topic-input">Tema ou tópico</label>
                  <input
                    id="edit-topic-input"
                    type="text"
                    class="input field-input"
                    [(ngModel)]="topicInput"
                    (keydown.enter)="triggerGenerateByTopic()"
                    placeholder="Ex.: Leis de Newton, Funções Quadráticas, Índices GIN..."
                    maxlength="300" />
                </div>

                <button
                  type="button"
                  class="btn btn-ai topic-btn"
                  [disabled]="aiRunning() || topicInput.trim().length < 3"
                  (click)="triggerGenerateByTopic()">
                  ✦ Gerar resumo com IA
                </button>
              </div>
            </div>
          }
        }

        <div class="doc-toolbar">
          <div class="doc-meta-left">
            @if (editingSummary; as current) {
              <div class="context-crumb static">
                <span class="ctx-dot" [style.background]="current.disciplineColorHex" aria-hidden="true"></span>
                <span class="ctx-disc">{{ current.disciplineName }}</span>
                <span class="ctx-sep" aria-hidden="true">/</span>
                <span class="ctx-lesson">{{ current.lessonTitle }}</span>
              </div>
            }
            @if (activeJob(); as job) {
              @if (job.status === 'COMPLETED') {
                <span class="telemetry-caption">
                  · {{ (job.latencyMs / 1000) | number:'1.1-1' }}s · {{ job.promptTokens + job.replyTokens }} tokens
                </span>
              }
            }
          </div>

          <div class="doc-toolbar-right">
            <div class="view-switch" role="group" aria-label="Modo de exibição do conteúdo">
              <button
                type="button"
                class="vs-opt"
                [class.active]="!previewMarkdown()"
                [attr.aria-pressed]="!previewMarkdown()"
                (click)="previewMarkdown.set(false)">
                Editar
              </button>
              <button
                type="button"
                class="vs-opt"
                [class.active]="previewMarkdown()"
                [attr.aria-pressed]="previewMarkdown()"
                (click)="previewMarkdown.set(true)">
                Visualizar
              </button>
            </div>
          </div>
        </div>

        <div class="doc-canvas">
          <label for="edit-summary-title" class="sr-only">Título do resumo</label>
          <input
            id="edit-summary-title"
            type="text"
            class="doc-title-input"
            [(ngModel)]="title"
            placeholder="Título do resumo..."
            maxlength="200" />

          <label for="edit-summary-content" class="sr-only">Conteúdo do resumo em Markdown</label>
          @if (!previewMarkdown()) {
            <textarea
              id="edit-summary-content"
              class="doc-textarea"
              rows="12"
              [(ngModel)]="content"
              placeholder="Escreva ou revise o resumo em Markdown..."></textarea>
          } @else {
            <div class="doc-preview markdown-body" [innerHTML]="markdown.renderMarkdown(content)"></div>
          }
        </div>

        <div class="tags-bar">
          <label for="edit-tag-input" class="tags-label">Tags</label>
          <div class="tags-editor">
            @for (tag of tags(); track tag) {
              <span class="tag-pill">
                #{{ tag }}
                <button type="button" class="tag-remove" [attr.aria-label]="'Remover tag ' + tag" (click)="removeTag(tag)">×</button>
              </span>
            }
            <input
              id="edit-tag-input"
              type="text"
              class="tag-inline-input"
              [(ngModel)]="tagDraft"
              (keydown.enter)="addTagFromDraft($event)"
              (keydown.,)="addTagFromDraft($event)"
              placeholder="Adicionar tag e pressionar Enter..." />
          </div>
        </div>

        @if (extractedConcepts().length) {
          <div class="graph-preview-pill">
            <strong>Grafo:</strong> {{ extractedConcepts().length }} conceitos e {{ extractedRelations().length }} conexões serão vinculados ({{ extractedConcepts().join(', ') }}).
          </div>
        }

        @if (saveError()) {
          <div class="alert alert-danger" role="alert">{{ saveError() }}</div>
        }

        <div class="wizard-footer">
          <button type="button" class="btn btn-ghost" (click)="cancel.emit()">Cancelar</button>
          <button
            type="button"
            class="btn btn-primary"
            [disabled]="saving() || !canSave()"
            (click)="submitSummary()">
            {{ saving() ? 'Salvando...' : 'Salvar alterações' }}
          </button>
        </div>
      }
    </section>
  `,
  styles: [`
    /* Canvas aberto estilo Grok: sem card externo envolvente */
    .studio-shell {
      max-width: 780px;
      margin: 0 auto;
      padding: 4px 0 28px;
      display: flex;
      flex-direction: column;
      gap: 18px;
    }
    .studio-header {
      display: flex;
      justify-content: space-between;
      align-items: center;
      gap: 12px;
      flex-wrap: wrap;
    }
    .header-actions { display: flex; align-items: center; gap: 6px; }
    .studio-title {
      margin: 0;
      font-size: 1.45rem;
      font-weight: 600;
      letter-spacing: -0.025em;
      color: var(--text-primary);
    }

    /* Stepper solto direto no canvas (sem capsula envolvente) */
    .wizard-stepper {
      display: flex;
      align-items: center;
      gap: 10px;
      padding: 2px 0;
    }
    .step-item {
      display: inline-flex;
      align-items: center;
      gap: 8px;
      padding: 4px 2px;
      border: none;
      background: transparent;
      color: var(--text-muted);
      font-size: 0.84rem;
      font-weight: 600;
      cursor: pointer;
      white-space: nowrap;
      transition: color 0.16s ease, opacity 0.16s ease;
    }
    .step-item:disabled { opacity: 0.55; cursor: not-allowed; }
    .step-item:hover:not(:disabled):not(.active) { color: var(--text-primary); }
    .step-item.active { color: var(--text-primary); }
    .step-item.completed { color: var(--text-secondary); }
    .step-num {
      width: 22px;
      height: 22px;
      border-radius: 50%;
      display: grid;
      place-items: center;
      font-size: 0.74rem;
      font-weight: 700;
      border: 1px solid var(--border-color);
      background: var(--bg-surface);
      color: var(--text-secondary);
      transition: background-color 0.16s ease, color 0.16s ease, border-color 0.16s ease;
    }
    .step-item.active .step-num {
      background: var(--cta-bg);
      color: var(--cta-text);
      border-color: var(--cta-bg);
    }
    .step-item.completed .step-num {
      background: var(--success-soft);
      color: var(--success);
      border-color: var(--success-border);
    }
    .step-connector {
      flex: 1;
      height: 1px;
      background: var(--border-color);
      min-width: 16px;
      transition: background-color 0.2s ease;
    }
    .step-connector.filled { background: var(--text-muted); }

    /* Transicoes horizontais do Carrossel / Wizard */
    .wizard-stage { overflow-x: clip; overflow-y: visible; padding: 2px; margin: -2px; }
    .wizard-pane { display: flex; flex-direction: column; gap: 16px; }
    .wizard-pane.slide-forward { animation: slideFromRight 0.22s cubic-bezier(0.22, 1, 0.36, 1); }
    .wizard-pane.slide-back { animation: slideFromLeft 0.22s cubic-bezier(0.22, 1, 0.36, 1); }
    @keyframes slideFromRight {
      from { opacity: 0; transform: translateX(26px); }
      to { opacity: 1; transform: translateX(0); }
    }
    @keyframes slideFromLeft {
      from { opacity: 0; transform: translateX(-26px); }
      to { opacity: 1; transform: translateX(0); }
    }

    /* Cards de selecao de origem (Etapa 1) com alto contraste sobre o canvas */
    .mode-cards {
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 12px;
    }
    .mode-card {
      text-align: left;
      padding: 15px 16px;
      border-radius: var(--radius-md);
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      color: var(--text-primary);
      cursor: pointer;
      display: flex;
      flex-direction: column;
      gap: 5px;
      transition: border-color 0.15s ease, background-color 0.15s ease, box-shadow 0.15s ease;
    }
    .mode-card:hover {
      border-color: var(--text-muted);
      background: var(--bg-elevated);
    }
    .mode-card.active {
      border-color: var(--text-primary);
      background: var(--bg-elevated);
      box-shadow: inset 0 0 0 1px var(--text-primary);
    }
    .mode-card.active:hover {
      border-color: var(--text-primary);
      background: var(--bg-hover);
    }
    .mc-title { font-size: 0.92rem; font-weight: 600; color: var(--text-primary); }
    .mc-sub { font-size: 0.78rem; color: var(--text-muted); line-height: 1.45; }
    .manual-hint-panel { padding: 14px 16px; }

    /* Paineis elevados direto sobre --bg-page */
    .surface-panel {
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      border-radius: var(--radius-md);
      padding: 18px;
      display: flex;
      flex-direction: column;
      gap: 14px;
    }
    .field-input {
      background: var(--bg-page);
      border-color: var(--border-color);
    }

    /* Resumo compacto da etapa anterior (Etapa 2) */
    .origin-recap {
      display: flex;
      align-items: center;
      gap: 10px;
      flex-wrap: wrap;
      padding: 10px 14px;
      border-radius: var(--radius-md);
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      font-size: 0.84rem;
    }
    .recap-badge {
      padding: 2px 10px;
      border-radius: var(--radius-pill);
      background: var(--bg-elevated);
      border: 1px solid var(--border-color);
      color: var(--text-primary);
      font-size: 0.75rem;
      font-weight: 600;
    }
    .recap-text {
      flex: 1;
      min-width: 140px;
      color: var(--text-secondary);
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
    }
    .recap-ready {
      font-size: 0.76rem;
      font-weight: 600;
      color: var(--success);
      white-space: nowrap;
    }

    /* Barra compacta da Etapa 3 / Edicao */
    .doc-toolbar {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      flex-wrap: wrap;
    }
    .doc-meta-left {
      display: flex;
      align-items: center;
      gap: 8px;
      flex-wrap: wrap;
      min-width: 0;
    }
    .context-crumb {
      display: inline-flex;
      align-items: center;
      gap: 7px;
      padding: 4px 10px 4px 2px;
      border-radius: var(--radius-sm);
      border: 1px solid transparent;
      background: transparent;
      color: var(--text-secondary);
      font-size: 0.85rem;
      cursor: pointer;
      transition: background-color 0.14s ease, border-color 0.14s ease, color 0.14s ease;
    }
    .context-crumb:hover:not(.static) {
      background: var(--bg-surface);
      border-color: var(--border-color);
      padding-left: 10px;
      color: var(--text-primary);
    }
    .context-crumb.static { cursor: default; padding-left: 0; }
    .ctx-dot { width: 8px; height: 8px; border-radius: 50%; flex-shrink: 0; }
    .ctx-disc { font-weight: 600; color: var(--text-primary); }
    .ctx-sep { color: var(--text-muted); }
    .ctx-lesson { color: var(--text-secondary); }
    .ctx-edit-hint {
      font-size: 0.76rem;
      color: var(--text-muted);
      opacity: 0.7;
      transition: opacity 0.14s ease, color 0.14s ease;
    }
    .context-crumb:hover .ctx-edit-hint { opacity: 1; color: var(--text-primary); }
    .telemetry-caption {
      font-size: 0.78rem;
      color: var(--text-muted);
      font-family: var(--font-mono);
      white-space: nowrap;
    }
    .doc-toolbar-right {
      display: flex;
      align-items: center;
      gap: 8px;
    }

    /* Seletor Editar | Visualizar de alto contraste */
    .view-switch {
      display: inline-flex;
      align-items: center;
      gap: 2px;
      padding: 3px;
      border-radius: var(--radius-pill);
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
    }
    .vs-opt {
      padding: 4px 12px;
      border: none;
      border-radius: var(--radius-pill);
      background: transparent;
      color: var(--text-muted);
      font-size: 0.78rem;
      font-weight: 600;
      cursor: pointer;
      transition: background-color 0.14s ease, color 0.14s ease;
    }
    .vs-opt:hover:not(.active) { color: var(--text-primary); }
    .vs-opt.active {
      background: var(--cta-bg);
      color: var(--cta-text);
    }

    /* Documento limpo estilo Notion / Grok Canvas */
    .doc-canvas {
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      border-radius: var(--radius-lg);
      padding: 24px 26px;
      display: flex;
      flex-direction: column;
      gap: 16px;
    }
    .doc-title-input {
      width: 100%;
      border: none;
      border-bottom: 1px solid var(--border-subtle);
      background: transparent;
      color: var(--text-primary);
      font-size: 1.42rem;
      font-weight: 700;
      letter-spacing: -0.02em;
      padding: 0 0 12px;
      outline: none;
      transition: border-color 0.15s ease;
    }
    .doc-title-input::placeholder { color: var(--text-muted); font-weight: 500; }
    .doc-title-input:focus { border-bottom-color: var(--text-primary); }
    .doc-textarea {
      width: 100%;
      border: none;
      background: transparent;
      color: var(--text-primary);
      font-family: var(--font-mono);
      font-size: 0.86rem;
      line-height: 1.65;
      resize: vertical;
      outline: none;
      padding: 0;
    }
    .doc-textarea::placeholder { color: var(--text-muted); }
    .doc-preview { min-height: 200px; }
    .doc-preview :first-child { margin-top: 0; }

    /* Barra compacta de Tags */
    .tags-bar {
      display: flex;
      align-items: center;
      gap: 10px;
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      border-radius: var(--radius-md);
      padding: 8px 12px;
    }
    .tags-label {
      font-size: 0.78rem;
      font-weight: 600;
      color: var(--text-muted);
      white-space: nowrap;
    }
    .tags-editor {
      flex: 1;
      display: flex;
      flex-wrap: wrap;
      align-items: center;
      gap: 6px;
    }
    .tag-pill {
      display: inline-flex;
      align-items: center;
      gap: 4px;
      padding: 3px 9px;
      border-radius: var(--radius-pill);
      background: var(--brand-primary-soft);
      border: 1px solid var(--brand-primary-border);
      color: var(--brand-primary);
      font-size: 0.78rem;
      font-weight: 600;
    }
    .tag-remove { border: none; background: transparent; color: inherit; cursor: pointer; font-weight: 700; padding: 0 2px; }
    .tag-inline-input {
      flex: 1;
      min-width: 160px;
      border: none;
      outline: none;
      padding: 4px;
      background: transparent;
      color: var(--text-primary);
      font-size: 0.85rem;
    }
    .tag-inline-input::placeholder { color: var(--text-muted); }

    .wizard-footer {
      display: flex;
      align-items: center;
      justify-content: space-between;
      gap: 10px;
      padding-top: 10px;
      border-top: 1px solid var(--border-subtle);
    }
    .footer-right { display: flex; align-items: center; gap: 8px; }

    .tabs-bar {
      display: flex;
      gap: 4px;
      padding: 4px;
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      border-radius: var(--radius-pill);
      align-self: flex-start;
    }
    .tab-btn {
      padding: 6px 14px;
      border-radius: var(--radius-pill);
      border: none;
      background: transparent;
      color: var(--text-muted);
      font-weight: 600;
      font-size: 0.82rem;
      cursor: pointer;
    }
    .tab-btn.active { background: var(--cta-bg); color: var(--cta-text); }

    .dropzone {
      border: 1.5px dashed var(--border-color);
      border-radius: var(--radius-md);
      background: var(--bg-page);
      padding: 24px;
      text-align: center;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 8px;
      transition: background-color 0.15s ease, border-color 0.15s ease;
    }
    .dropzone.dragging { background: var(--accent-ai-soft); border-color: var(--accent-ai); }
    .drop-title { margin: 0; font-size: 0.92rem; color: var(--text-primary); }
    .drop-hint { margin: 0; font-size: 0.8rem; color: var(--text-muted); }

    .preview-box { display: flex; flex-direction: column; gap: 10px; }
    .preview-header { display: flex; justify-content: space-between; align-items: center; flex-wrap: wrap; gap: 8px; font-size: 0.83rem; }
    .preview-stats { margin-left: 8px; color: var(--text-muted); font-family: var(--font-mono); font-size: 0.76rem; }
    .strategy-pill { font-size: 0.74rem; font-weight: 600; padding: 3px 9px; border-radius: var(--radius-pill); background: var(--bg-elevated); border: 1px solid var(--border-color); color: var(--text-secondary); }
    .strategy-pill.map-reduce { background: var(--warning-soft); border-color: var(--warning-border); color: var(--warning); }
    .preview-textarea { font-family: var(--font-mono); font-size: 0.81rem; }
    .ai-trigger-row { display: flex; justify-content: flex-end; }
    .topic-row { display: flex; align-items: flex-end; gap: 10px; flex-wrap: wrap; }
    .flex-1 { flex: 1; min-width: 240px; }
    .topic-btn { height: 42px; }

    .job-banner {
      padding: 12px 14px;
      border-radius: var(--radius-md);
      background: var(--accent-ai-soft);
      border: 1px solid var(--accent-ai-border);
      color: var(--accent-ai);
      display: flex;
      flex-direction: column;
      gap: 8px;
    }
    .job-banner.failed { background: var(--danger-soft); border-color: var(--danger-border); color: var(--danger); }
    .job-top { display: flex; justify-content: space-between; align-items: center; gap: 8px; font-size: 0.86rem; font-weight: 600; }
    .progress-track { width: 100%; height: 6px; background: var(--bg-surface); border-radius: var(--radius-pill); overflow: hidden; }
    .progress-fill { height: 100%; background: var(--accent-ai-solid); transition: width 0.3s ease; }

    .lesson-box-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; flex-wrap: wrap; }
    .box-label { font-size: 0.84rem; font-weight: 600; color: var(--text-primary); }
    .link-toggle {
      background: transparent;
      border: none;
      color: var(--brand-primary);
      font-size: 0.8rem;
      font-weight: 600;
      cursor: pointer;
      padding: 2px 4px;
    }
    .link-toggle:hover { text-decoration: underline; }
    .quick-create-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 14px; }

    .graph-preview-pill {
      font-size: 0.8rem;
      padding: 10px 12px;
      border-radius: var(--radius-sm);
      background: var(--warning-soft);
      border: 1px solid var(--warning-border);
      color: var(--warning);
    }
    .alert { padding: 10px 12px; border-radius: var(--radius-sm); font-size: 0.85rem; font-weight: 500; }
    .alert-danger { background: var(--danger-soft); color: var(--danger); border: 1px solid var(--danger-border); }

    @media (max-width: 680px) {
      .mode-cards { grid-template-columns: 1fr; }
      .quick-create-grid { grid-template-columns: 1fr; }
      .wizard-stepper { overflow-x: auto; }
      .doc-canvas { padding: 18px 16px; }
      .tags-bar { flex-direction: column; align-items: flex-start; }
    }
  `]
})
export class SummaryStudioComponent implements OnChanges, OnDestroy {
  private readonly api = inject(ApiService);
  readonly markdown = inject(MarkdownService);

  @Input() disciplines: Discipline[] = [];
  @Input() lessons: Lesson[] = [];
  @Input() preselectedLessonId: string | null = null;
  @Input() preselectedDisciplineName: string | null = null;
  @Input() initialTopic: string | null = null;
  @Input() autoRunTopic = false;
  @Input() initialFile: File | null = null;
  @Input() editingSummary: Summary | null = null;
  @Input() sessionKey = 0;

  @Output() saved = new EventEmitter<Summary>();
  @Output() cancel = new EventEmitter<void>();

  readonly wizardStep = signal<WizardStep>(1);
  readonly slideDirection = signal<'forward' | 'back'>('forward');
  readonly activeTab = signal<StudioTab>('file');
  readonly aiAssistantExpanded = signal(true);
  readonly isDragging = signal(false);
  readonly extracting = signal(false);
  readonly extractionError = signal<string | null>(null);
  readonly extracted = signal<ExtractedTextResponse | null>(null);
  readonly activeJob = signal<AiJob | null>(null);
  readonly aiRunning = signal(false);
  readonly previewMarkdown = signal(false);
  readonly saving = signal(false);
  readonly saveError = signal<string | null>(null);
  readonly useExistingLesson = signal(false);

  readonly tags = signal<string[]>([]);
  readonly extractedConcepts = signal<string[]>([]);
  readonly extractedRelations = signal<ConceptRelation[]>([]);

  selectedLessonId = '';
  quickDisciplineName = '';
  quickLessonTitle = '';
  extractedTextEditable = '';
  topicInput = '';

  title = '';
  content = '';
  tagDraft = '';

  sourceType: 'MANUAL' | 'FILE_AI' | 'TOPIC_AI' = 'MANUAL';
  sourceFilename: string | null = null;
  promptTokens: number | null = null;
  replyTokens: number | null = null;
  aiModel: string | null = null;

  private pollTimer: ReturnType<typeof setInterval> | null = null;
  private pollStartedAt = 0;
  private readonly pollTimeoutMs = 120_000;
  private aiGeneratedInCurrentEdit = false;
  private lastGeneratedOriginKey: string | null = null;
  private pendingOriginKey: string | null = null;
  private createdDisciplineCache: { nameKey: string; id: string } | null = null;
  private createdLessonCache: { disciplineId: string; titleKey: string; id: string } | null = null;

  ngOnChanges(changes: SimpleChanges): void {
    const switchedToNewSession =
      (changes['sessionKey'] && !this.editingSummary) ||
      (changes['editingSummary'] && !this.editingSummary && changes['editingSummary'].previousValue);

    if (switchedToNewSession) {
      this.resetStudioForm();
    }

    if ((changes['editingSummary'] || changes['sessionKey']) && this.editingSummary) {
      this.resetStudioForm();
      const s = this.editingSummary;
      this.selectedLessonId = s.lessonId;
      this.title = s.title;
      this.content = s.content;
      this.tags.set([...s.tags]);
      this.sourceType = s.sourceType;
      this.sourceFilename = s.sourceFilename;
      this.aiAssistantExpanded.set(false);
      this.activeTab.set('file');
      return;
    }

    if ((changes['preselectedLessonId'] || changes['sessionKey']) && this.preselectedLessonId) {
      const target = this.lessons.find(l => l.id === this.preselectedLessonId && !l.hasSummary);
      if (target) {
        this.selectedLessonId = target.id;
        this.useExistingLesson.set(true);
      }
    }

    if ((changes['preselectedDisciplineName'] || changes['sessionKey']) && this.preselectedDisciplineName) {
      this.quickDisciplineName = this.preselectedDisciplineName;
      this.useExistingLesson.set(false);
    }

    if ((changes['initialTopic'] || changes['sessionKey']) && this.initialTopic) {
      this.topicInput = this.initialTopic;
      this.activeTab.set('topic');
      if (!this.useExistingLesson() && !this.quickLessonTitle) {
        this.quickLessonTitle = this.initialTopic;
      }
      if (this.autoRunTopic && this.topicInput.trim().length >= 3 && !this.aiRunning()) {
        // Vindo da Home com tema pronto: dispara a IA em paralelo e ja abre na Etapa 2 (Disciplina e Aula)
        this.wizardStep.set(2);
        this.triggerGenerateByTopic();
      }
    }

    if ((changes['initialFile'] || changes['sessionKey']) && this.initialFile) {
      this.activeTab.set('file');
      this.wizardStep.set(1);
      this.uploadAndExtract(this.initialFile);
    }
  }

  ngOnDestroy(): void {
    const runningJob = this.activeJob();
    if (this.aiRunning() && runningJob?.id) {
      this.api.cancelAiJob(runningJob.id).subscribe({ error: () => {} });
    }
    this.stopPolling();
  }

  // ==================== NAVEGACAO DO WIZARD ====================

  selectTab(tab: StudioTab): void {
    this.activeTab.set(tab);
    if (tab === 'manual' && !this.editingSummary && !this.activeJob()) {
      this.sourceType = 'MANUAL';
    }
  }

  selectManualAndAdvance(): void {
    this.selectTab('manual');
    this.goToStep(2);
  }

  canEnterStep2(): boolean {
    if (this.activeTab() === 'manual') return true;
    if (this.activeTab() === 'topic') return this.topicInput.trim().length >= 3;
    return this.extractedTextEditable.trim().length >= 30;
  }

  isStep2Valid(): boolean {
    if (this.useExistingLesson() && this.availableLessons().length > 0) {
      return Boolean(this.selectedLessonId);
    }
    return Boolean(this.quickDisciplineName.trim() && this.quickLessonTitle.trim());
  }

  hasGeneratedContent(): boolean {
    return Boolean(this.title.trim() || this.content.trim());
  }

  private currentOriginKey(): string {
    if (this.activeTab() === 'topic') {
      return `topic:${this.topicInput.trim().toLowerCase()}`;
    }
    if (this.activeTab() === 'file') {
      return `file:${this.sourceFilename ?? ''}:${this.extractedTextEditable.trim().length}`;
    }
    return 'manual';
  }

  isGeneratedUpToDate(): boolean {
    return this.hasGeneratedContent() && this.lastGeneratedOriginKey === this.currentOriginKey();
  }

  canEnterStep3(): boolean {
    if (!this.canEnterStep2() || !this.isStep2Valid()) return false;
    return this.activeTab() === 'manual' || this.hasGeneratedContent();
  }

  goToStep(target: WizardStep): void {
    if (target === 2 && !this.canEnterStep2()) return;
    if (target === 3 && !this.canEnterStep3()) return;
    this.slideDirection.set(target >= this.wizardStep() ? 'forward' : 'back');
    this.wizardStep.set(target);
  }

  advanceFromStep1(): void {
    if (!this.canEnterStep2()) return;
    if (this.activeTab() === 'topic' && !this.useExistingLesson() && !this.quickLessonTitle.trim()) {
      this.quickLessonTitle = this.topicInput.trim();
    }
    this.goToStep(2);
  }

  advanceFromStep2(): void {
    if (!this.isStep2Valid()) return;
    if (this.activeTab() === 'manual') {
      this.sourceType = 'MANUAL';
      if (!this.title.trim()) {
        this.title = this.resolvedLessonLabel();
      }
      this.goToStep(3);
      return;
    }
    if (this.isGeneratedUpToDate() && !this.aiRunning()) {
      this.goToStep(3);
      return;
    }
    this.runAiForCurrentOrigin();
  }

  runAiForCurrentOrigin(): void {
    if (this.activeTab() === 'file') {
      this.triggerSummarizeFromFile();
    } else if (this.activeTab() === 'topic') {
      this.triggerGenerateByTopic();
    }
  }

  originBadgeLabel(): string {
    switch (this.activeTab()) {
      case 'file': return 'Arquivo + IA';
      case 'topic': return '✦ Por Tema';
      default: return 'Manual';
    }
  }

  originSummaryText(): string {
    if (this.activeTab() === 'file') {
      const ext = this.extracted();
      return ext ? `${ext.filename} · ${ext.estimatedPages} pág.` : 'Texto extraído';
    }
    if (this.activeTab() === 'topic') {
      return this.topicInput.trim() || 'Tema livre';
    }
    return 'Escrita direta em Markdown';
  }

  resolvedDisciplineLabel(): string {
    if (this.useExistingLesson() && this.availableLessons().length > 0) {
      return this.selectedLesson()?.disciplineName ?? 'Disciplina';
    }
    return this.quickDisciplineName.trim() || 'Disciplina';
  }

  resolvedLessonLabel(): string {
    if (this.useExistingLesson() && this.availableLessons().length > 0) {
      return this.selectedLesson()?.title ?? 'Aula';
    }
    return this.quickLessonTitle.trim() || 'Aula';
  }

  private resetStudioForm(): void {
    this.stopPolling();
    this.wizardStep.set(1);
    this.slideDirection.set('forward');
    this.aiRunning.set(false);
    this.activeJob.set(null);
    this.extracting.set(false);
    this.extractionError.set(null);
    this.extracted.set(null);
    this.extractedTextEditable = '';
    this.topicInput = '';
    this.title = '';
    this.content = '';
    this.tagDraft = '';
    this.tags.set([]);
    this.extractedConcepts.set([]);
    this.extractedRelations.set([]);
    this.previewMarkdown.set(false);
    this.saveError.set(null);
    this.sourceType = 'MANUAL';
    this.sourceFilename = null;
    this.promptTokens = null;
    this.replyTokens = null;
    this.aiModel = null;
    this.selectedLessonId = '';
    this.quickDisciplineName = '';
    this.quickLessonTitle = '';
    this.useExistingLesson.set(false);
    this.aiGeneratedInCurrentEdit = false;
    this.lastGeneratedOriginKey = null;
    this.pendingOriginKey = null;
    this.createdDisciplineCache = null;
    this.createdLessonCache = null;
    this.activeTab.set('file');
    this.aiAssistantExpanded.set(true);
  }

  availableLessons(): Lesson[] {
    return this.lessons.filter(l => !l.hasSummary);
  }

  availableLessonsByDiscipline(disciplineId: string): Lesson[] {
    return this.lessons.filter(l => l.disciplineId === disciplineId && !l.hasSummary);
  }

  disciplinesWithAvailableLessons(): Discipline[] {
    const ids = new Set(this.availableLessons().map(l => l.disciplineId));
    return this.disciplines.filter(d => ids.has(d.id));
  }

  toggleLessonPickMode(): void {
    const next = !this.useExistingLesson();
    this.useExistingLesson.set(next);
    if (next && !this.selectedLessonId) {
      this.selectedLessonId = this.availableLessons()[0]?.id ?? '';
    }
  }

  selectedLesson(): Lesson | undefined {
    return this.lessons.find(l => l.id === this.selectedLessonId);
  }

  onDragOver(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(true);
  }

  onDrop(event: DragEvent): void {
    event.preventDefault();
    this.isDragging.set(false);
    const file = event.dataTransfer?.files?.[0];
    if (file) {
      this.uploadAndExtract(file);
    }
  }

  onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.uploadAndExtract(file);
      input.value = '';
    }
  }

  private uploadAndExtract(file: File): void {
    this.extracting.set(true);
    this.extractionError.set(null);
    this.extracted.set(null);

    this.api.extractFileText(file).subscribe({
      next: res => {
        this.extracted.set(res);
        this.extractedTextEditable = res.text;
        this.sourceFilename = res.filename;
        if (!this.useExistingLesson() && !this.quickLessonTitle) {
          this.quickLessonTitle = res.filename.replace(/\.[^.]+$/, '');
        }
        this.extracting.set(false);
      },
      error: err => {
        this.extractionError.set(err?.error?.detail ?? 'Não foi possível extrair o texto deste arquivo.');
        this.extracting.set(false);
      }
    });
  }

  triggerSummarizeFromFile(): void {
    const lesson = this.selectedLesson();
    this.pendingOriginKey = `file:${this.sourceFilename ?? ''}:${this.extractedTextEditable.trim().length}`;
    this.aiRunning.set(true);
    this.saveError.set(null);
    this.sourceType = 'FILE_AI';

    this.api.startSummarizeTextJob({
      lessonId: lesson?.id ?? null,
      disciplineName: lesson?.disciplineName ?? (this.quickDisciplineName.trim() || undefined),
      lessonTitle: lesson?.title ?? (this.quickLessonTitle.trim() || undefined),
      sourceFilename: this.extracted()?.filename,
      text: this.extractedTextEditable,
      depth: 'COMPLETO'
    }).subscribe({
      next: job => {
        this.activeJob.set(job);
        this.startPolling(job.id);
      },
      error: err => this.handleAiStartError('FILE_SUMMARY', err)
    });
  }

  triggerGenerateByTopic(): void {
    if (this.topicInput.trim().length < 3 || this.aiRunning()) return;
    const lesson = this.selectedLesson();
    this.pendingOriginKey = `topic:${this.topicInput.trim().toLowerCase()}`;
    this.aiRunning.set(true);
    this.saveError.set(null);
    this.sourceType = 'TOPIC_AI';

    this.api.startGenerateTopicJob({
      lessonId: lesson?.id ?? null,
      disciplineName: lesson?.disciplineName ?? (this.quickDisciplineName.trim() || undefined),
      lessonTitle: lesson?.title ?? (this.quickLessonTitle.trim() || this.topicInput.trim()),
      topic: this.topicInput.trim(),
      depth: 'COMPLETO'
    }).subscribe({
      next: job => {
        this.activeJob.set(job);
        this.startPolling(job.id);
      },
      error: err => this.handleAiStartError('TOPIC_GENERATION', err)
    });
  }

  private handleAiStartError(mode: 'FILE_SUMMARY' | 'TOPIC_GENERATION', err: any): void {
    this.aiRunning.set(false);
    this.activeJob.set({
      id: '', lessonId: null, mode, status: 'FAILED',
      progressPct: 0, stageLabel: 'Erro', strategy: null, suggestedTitle: null,
      resultMarkdown: null, suggestedTags: [], extractedConcepts: [], extractedRelations: [],
      promptTokens: 0, replyTokens: 0, latencyMs: 0, aiModel: null,
      errorMessage: err?.error?.detail ?? 'Erro ao iniciar geração com IA.',
      createdAt: '', completedAt: null
    });
  }

  cancelActiveJob(): void {
    const job = this.activeJob();
    if (!job?.id) return;
    this.api.cancelAiJob(job.id).subscribe({
      next: updated => {
        this.activeJob.set(updated);
        this.stopPolling();
        this.aiRunning.set(false);
      }
    });
  }

  private startPolling(jobId: string): void {
    this.stopPolling();
    this.pollStartedAt = Date.now();
    this.pollTimer = setInterval(() => {
      if (Date.now() - this.pollStartedAt > this.pollTimeoutMs) {
        this.failActiveJob('O processamento excedeu o tempo limite de 2 minutos. Tente novamente.');
        return;
      }
      this.api.getAiJob(jobId).subscribe({
        next: job => {
          this.activeJob.set(job);
          if (job.status === 'COMPLETED') {
            this.stopPolling();
            this.aiRunning.set(false);
            this.applyAiResult(job);
          } else if (job.status === 'FAILED' || job.status === 'CANCELLED') {
            this.stopPolling();
            this.aiRunning.set(false);
          }
        },
        error: () => {
          this.failActiveJob('Perdemos a conexão com o servidor. Verifique sua rede e tente novamente.');
        }
      });
    }, 500);
  }

  private failActiveJob(message: string): void {
    this.stopPolling();
    this.aiRunning.set(false);
    const current = this.activeJob();
    this.activeJob.set({
      id: current?.id ?? '',
      lessonId: current?.lessonId ?? null,
      mode: current?.mode ?? 'FILE_SUMMARY',
      status: 'FAILED',
      progressPct: current?.progressPct ?? 0,
      stageLabel: 'Erro de comunicação',
      strategy: current?.strategy ?? null,
      suggestedTitle: null,
      resultMarkdown: null,
      suggestedTags: [],
      extractedConcepts: [],
      extractedRelations: [],
      promptTokens: current?.promptTokens ?? 0,
      replyTokens: current?.replyTokens ?? 0,
      latencyMs: current?.latencyMs ?? 0,
      aiModel: current?.aiModel ?? null,
      errorMessage: message,
      createdAt: current?.createdAt ?? '',
      completedAt: null
    });
  }

  private stopPolling(): void {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = null;
    }
  }

  private applyAiResult(job: AiJob): void {
    if (job.suggestedTitle) this.title = job.suggestedTitle;
    if (job.resultMarkdown) this.content = job.resultMarkdown;
    if (job.suggestedTags?.length) {
      if (this.editingSummary) {
        this.tags.set(this.dedupeTagsAccentInsensitive(job.suggestedTags));
      } else {
        this.tags.set(this.dedupeTagsAccentInsensitive([...this.tags(), ...job.suggestedTags]));
      }
    }
    this.extractedConcepts.set(job.extractedConcepts ?? []);
    this.extractedRelations.set(job.extractedRelations ?? []);
    this.promptTokens = job.promptTokens;
    this.replyTokens = job.replyTokens;
    this.aiModel = job.aiModel;
    this.aiGeneratedInCurrentEdit = true;
    this.lastGeneratedOriginKey = this.pendingOriginKey ?? this.currentOriginKey();
    this.previewMarkdown.set(true);

    // No Wizard: avanca automaticamente para a Etapa 3 assim que a IA termina (se Disciplina/Aula ja estiver preenchida)
    if (!this.editingSummary && this.wizardStep() === 2 && this.isStep2Valid()) {
      this.goToStep(3);
    }
  }

  private normalizeKey(value: string): string {
    return value
      .trim()
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase();
  }

  private dedupeTagsAccentInsensitive(list: string[]): string[] {
    const byKey = new Map<string, string>();
    for (const raw of list) {
      const clean = raw.trim().replace(/^#+/, '').replace(/\s+/g, '-').toLowerCase();
      if (!clean) continue;
      const key = this.normalizeKey(clean);
      const prev = byKey.get(key);
      if (!prev || (prev === key && clean !== key)) {
        byKey.set(key, clean);
      }
    }
    return Array.from(byKey.values());
  }

  addTagFromDraft(event: Event): void {
    event.preventDefault();
    const cleaned = this.tagDraft.trim().replace(/^#+/, '').replace(/\s+/g, '-').toLowerCase();
    if (cleaned) {
      this.tags.set(this.dedupeTagsAccentInsensitive([...this.tags(), cleaned]));
    }
    this.tagDraft = '';
  }

  removeTag(tag: string): void {
    this.tags.set(this.tags().filter(t => t !== tag));
  }

  canSave(): boolean {
    const hasContent = Boolean(this.title.trim() && this.content.trim());
    if (!hasContent) return false;
    if (this.editingSummary) return true;
    return this.isStep2Valid();
  }

  async submitSummary(): Promise<void> {
    if (!this.canSave()) return;
    if (this.tagDraft.trim()) {
      const cleaned = this.tagDraft.trim().replace(/^#+/, '').replace(/\s+/g, '-').toLowerCase();
      if (cleaned) {
        this.tags.set(this.dedupeTagsAccentInsensitive([...this.tags(), cleaned]));
      }
      this.tagDraft = '';
    }

    this.saving.set(true);
    this.saveError.set(null);

    try {
      if (this.editingSummary) {
        const payload: SummaryUpdateRequest = {
          title: this.title.trim(),
          content: this.content.trim(),
          tags: this.tags(),
          sourceType: this.aiGeneratedInCurrentEdit ? this.sourceType : undefined,
          sourceFilename: this.aiGeneratedInCurrentEdit ? this.sourceFilename : undefined,
          promptTokens: this.aiGeneratedInCurrentEdit ? this.promptTokens : undefined,
          replyTokens: this.aiGeneratedInCurrentEdit ? this.replyTokens : undefined,
          aiModel: this.aiGeneratedInCurrentEdit ? this.aiModel : undefined,
          concepts: this.extractedConcepts().length ? this.extractedConcepts() : undefined,
          relations: this.extractedRelations().length ? this.extractedRelations() : undefined
        };
        const res = await firstValueFrom(this.api.updateSummary(this.editingSummary.id, payload));
        this.saving.set(false);
        this.saved.emit(res);
        return;
      }

      let targetLessonId = this.selectedLessonId;
      if (!this.useExistingLesson() || this.availableLessons().length === 0) {
        const discName = this.quickDisciplineName.trim();
        const discKey = this.normalizeKey(discName);
        const existingDisc = this.disciplines.find(d => this.normalizeKey(d.name) === discKey);

        let disciplineId: string;
        if (existingDisc) {
          disciplineId = existingDisc.id;
        } else if (this.createdDisciplineCache?.nameKey === discKey) {
          disciplineId = this.createdDisciplineCache.id;
        } else {
          const created = await firstValueFrom(this.api.createDiscipline({ name: discName }));
          disciplineId = created.id;
          this.createdDisciplineCache = { nameKey: discKey, id: disciplineId };
        }

        const lessonTitle = this.quickLessonTitle.trim();
        const lessonKey = this.normalizeKey(lessonTitle);
        if (
          this.createdLessonCache &&
          this.createdLessonCache.disciplineId === disciplineId &&
          this.createdLessonCache.titleKey === lessonKey
        ) {
          targetLessonId = this.createdLessonCache.id;
        } else {
          const createdLesson = await firstValueFrom(
            this.api.createLesson({ disciplineId, title: lessonTitle })
          );
          targetLessonId = createdLesson.id;
          this.createdLessonCache = { disciplineId, titleKey: lessonKey, id: targetLessonId };
        }
      }

      const payload: SummaryUpsertRequest = {
        lessonId: targetLessonId,
        title: this.title.trim(),
        content: this.content.trim(),
        tags: this.tags(),
        sourceType: this.sourceType,
        sourceFilename: this.sourceFilename,
        promptTokens: this.promptTokens,
        replyTokens: this.replyTokens,
        aiModel: this.aiModel,
        overwriteExisting: false,
        concepts: this.extractedConcepts(),
        relations: this.extractedRelations()
      };
      const res = await firstValueFrom(this.api.createSummary(payload));
      this.saving.set(false);
      this.saved.emit(res);
    } catch (err: any) {
      this.saving.set(false);
      this.saveError.set(err?.error?.detail ?? 'Erro ao salvar resumo.');
    }
  }
}
