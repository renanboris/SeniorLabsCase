import { Component, EventEmitter, Input, Output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';

/**
 * Tela Inicial minimalista inspirada no Grok:
 * foco central unico + 3 botoes limpos de texto sem ruido visual.
 */
@Component({
  selector: 'app-home-command',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <section class="home-stage" aria-labelledby="home-heading">
      <div class="hero-block">
        <h1 id="home-heading" class="hero-title">O que vamos estudar hoje?</h1>

        <form class="command-bar" (ngSubmit)="onSubmit()" aria-label="Assistente inteligente de estudos">
          <input
            #quickFile
            type="file"
            accept=".pdf,.docx,.txt,.md"
            class="sr-only"
            (change)="onFilePicked($event)" />

          @if (mode() === 'ai') {
            <button
              type="button"
              class="attach-btn"
              title="Anexar PDF, DOCX ou TXT para resumir"
              aria-label="Anexar arquivo PDF, DOCX ou TXT"
              (click)="quickFile.click()">
              +
            </button>
          } @else {
            <span class="search-leading-icon" aria-hidden="true">⌕</span>
          }

          <label for="home-prompt" class="sr-only">
            {{ mode() === 'ai' ? 'Digite um tema para gerar resumo ou anexe um documento com a aula' : 'Buscar em títulos, tags ou conteúdo' }}
          </label>
          <input
            id="home-prompt"
            name="prompt"
            type="text"
            class="command-input"
            [(ngModel)]="promptText"
            [placeholder]="mode() === 'ai'
              ? 'Digite um tema para gerar resumo ou anexe um documento com a aula'
              : 'Buscar em títulos, tags ou conteúdo...'"
            autocomplete="off" />

          <div class="mode-switch" role="group" aria-label="Modo da barra principal">
            <button
              type="button"
              class="mode-opt"
              [class.active]="mode() === 'ai'"
              [class.ai-active]="mode() === 'ai'"
              [attr.aria-pressed]="mode() === 'ai'"
              (click)="setMode('ai')">
              ✦ IA
            </button>
            <button
              type="button"
              class="mode-opt"
              [class.active]="mode() === 'search'"
              [class.search-active]="mode() === 'search'"
              [attr.aria-pressed]="mode() === 'search'"
              (click)="setMode('search')">
              Buscar
            </button>
          </div>

          <button
            type="submit"
            class="send-btn"
            [disabled]="!promptText.trim()"
            [attr.aria-label]="mode() === 'ai' ? 'Gerar resumo com IA' : 'Buscar resumos'">
            ↑
          </button>
        </form>

        <div class="quick-actions" role="group" aria-label="Ações rápidas">
          <button type="button" class="action-card" (click)="openUploadStudio.emit()">
            <div class="ac-head">
              <span class="ac-title">Enviar Arquivo</span>
              <span class="ac-arrow" aria-hidden="true">↗</span>
            </div>
            <span class="ac-sub">PDF, DOCX ou TXT com pré-visualização e IA</span>
          </button>

          <button type="button" class="action-card" (click)="openSummaries.emit()">
            <div class="ac-head">
              <span class="ac-title">Meus Resumos</span>
              <span class="ac-arrow" aria-hidden="true">↗</span>
            </div>
            <span class="ac-sub">
              {{ totalSummaries === 0
                ? 'Organize aulas e busque em texto completo'
                : totalSummaries + (totalSummaries === 1 ? ' resumo salvo' : ' resumos salvos') + ' · Busca e filtros' }}
            </span>
          </button>

          <button type="button" class="action-card" (click)="openGraph.emit()">
            <div class="ac-head">
              <span class="ac-title">Mapa de Conhecimento</span>
              <span class="ac-arrow" aria-hidden="true">↗</span>
            </div>
            <span class="ac-sub">Conexões entre disciplinas, aulas e conceitos</span>
          </button>
        </div>
      </div>
    </section>
  `,
  styles: [`
    .home-stage {
      min-height: calc(100vh - 80px);
      display: flex;
      align-items: center;
      justify-content: center;
      padding: 24px 16px 56px;
    }
    .hero-block {
      width: 100%;
      max-width: 780px;
      display: flex;
      flex-direction: column;
      align-items: center;
      gap: 22px;
    }
    .hero-title {
      margin: 0;
      font-size: clamp(1.7rem, 3.2vw, 2.25rem);
      font-weight: 600;
      letter-spacing: -0.025em;
      color: var(--text-primary);
      text-align: center;
    }
    .command-bar {
      width: 100%;
      display: flex;
      align-items: center;
      gap: 8px;
      padding: 8px 10px;
      background: var(--bg-surface);
      border: 1px solid var(--border-color);
      border-radius: var(--radius-pill);
      box-shadow: var(--shadow-md);
      transition: border-color 0.16s ease, box-shadow 0.16s ease;
    }
    .command-bar:focus-within {
      border-color: var(--text-muted);
      box-shadow: 0 0 0 3px var(--brand-primary-soft), var(--shadow-md);
    }
    .attach-btn {
      width: 36px; height: 36px; border-radius: 50%; border: none;
      background: transparent; color: var(--text-secondary);
      font-size: 1.35rem; line-height: 1; cursor: pointer;
      display: grid; place-items: center; flex-shrink: 0;
      transition: background-color 0.14s ease, color 0.14s ease;
    }
    .attach-btn:hover { background: var(--bg-hover); color: var(--text-primary); }
    .search-leading-icon {
      width: 36px; height: 36px; border-radius: 50%;
      color: var(--text-muted); font-size: 1.15rem; line-height: 1;
      display: grid; place-items: center; flex-shrink: 0;
      user-select: none;
    }
    .command-input {
      flex: 1; min-width: 0; border: none; background: transparent;
      color: var(--text-primary); font-size: 0.96rem; padding: 6px 4px; outline: none;
    }
    .command-input::placeholder { color: var(--text-muted); }
    .mode-switch {
      display: inline-flex;
      align-items: center;
      gap: 3px;
      padding: 3px;
      border-radius: var(--radius-pill);
      background: var(--bg-page);
      border: 1px solid var(--border-color);
      flex-shrink: 0;
    }
    .mode-opt {
      padding: 5px 12px;
      border: 1px solid transparent;
      border-radius: var(--radius-pill);
      background: transparent;
      color: var(--text-muted);
      font-size: 0.78rem;
      font-weight: 600;
      cursor: pointer;
      transition: background-color 0.15s ease, color 0.15s ease, border-color 0.15s ease, box-shadow 0.15s ease;
    }
    .mode-opt:hover:not(.active) {
      color: var(--text-primary);
      background: var(--bg-hover);
    }
    .mode-opt.active {
      box-shadow: var(--shadow-sm);
    }
    .mode-opt.ai-active {
      background: var(--accent-ai-solid);
      color: #ffffff;
    }
    .mode-opt.search-active {
      background: var(--cta-bg);
      color: var(--cta-text);
    }
    .send-btn {
      width: 36px; height: 36px; border-radius: 50%; border: none;
      background: var(--cta-bg); color: var(--cta-text);
      font-size: 1.05rem; font-weight: 700; cursor: pointer;
      display: grid; place-items: center; flex-shrink: 0;
      transition: opacity 0.14s ease, transform 0.1s ease;
    }
    .send-btn:disabled { opacity: 0.28; cursor: not-allowed; }
    .send-btn:hover:not(:disabled) { opacity: 0.9; transform: translateY(-1px); }

    .quick-actions {
      width: 100%;
      display: grid;
      grid-template-columns: repeat(3, 1fr);
      gap: 10px;
    }
    .action-card {
      text-align: left;
      background: var(--bg-surface);
      border: 1px solid var(--border-subtle);
      border-radius: var(--radius-md);
      padding: 14px 16px;
      cursor: pointer;
      display: flex;
      flex-direction: column;
      gap: 5px;
      color: var(--text-primary);
      transition: border-color 0.15s ease, background-color 0.15s ease, transform 0.12s ease;
    }
    .action-card:hover {
      border-color: var(--border-color);
      background: var(--bg-elevated);
      transform: translateY(-1px);
    }
    .ac-head { display: flex; justify-content: space-between; align-items: center; gap: 6px; }
    .ac-title { font-size: 0.9rem; font-weight: 600; color: var(--text-primary); }
    .ac-arrow { font-size: 0.84rem; color: var(--text-muted); transition: transform 0.15s ease; }
    .action-card:hover .ac-arrow { color: var(--text-primary); transform: translate(1px, -1px); }
    .ac-sub { font-size: 0.78rem; color: var(--text-muted); line-height: 1.4; }

    @media (max-width: 720px) {
      .quick-actions { grid-template-columns: 1fr; }
      .home-stage { align-items: flex-start; padding-top: 40px; }
    }
  `]
})
export class HomeCommandComponent {
  @Input() totalDisciplines = 0;
  @Input() totalLessons = 0;
  @Input() totalSummaries = 0;

  @Output() generateTopic = new EventEmitter<string>();
  @Output() searchQuery = new EventEmitter<string>();
  @Output() uploadFile = new EventEmitter<File>();
  @Output() openUploadStudio = new EventEmitter<void>();
  @Output() openSummaries = new EventEmitter<void>();
  @Output() openGraph = new EventEmitter<void>();

  readonly mode = signal<'ai' | 'search'>('ai');
  promptText = '';

  setMode(next: 'ai' | 'search'): void {
    this.mode.set(next);
  }

  onSubmit(): void {
    const text = this.promptText.trim();
    if (!text) return;
    if (this.mode() === 'ai') {
      this.generateTopic.emit(text);
    } else {
      this.searchQuery.emit(text);
    }
    this.promptText = '';
  }

  onFilePicked(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    if (file) {
      this.uploadFile.emit(file);
      input.value = '';
    }
  }
}
