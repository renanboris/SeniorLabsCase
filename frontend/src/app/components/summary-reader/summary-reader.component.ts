import { Component, EventEmitter, Input, Output, inject } from '@angular/core';
import { CommonModule, DatePipe } from '@angular/common';
import { Summary } from '../../models/study.models';
import { MarkdownService } from '../../services/markdown.service';

@Component({
  selector: 'app-summary-reader',
  standalone: true,
  imports: [CommonModule, DatePipe],
  template: `
    @if (summary) {
      <article class="reader-card" aria-labelledby="reader-title">
        <div class="reader-topbar">
          <button type="button" class="btn btn-ghost btn-sm" (click)="back.emit()">
            ← Voltar aos resumos
          </button>
          <div class="reader-actions">
            <button type="button" class="btn btn-secondary btn-sm" (click)="edit.emit(summary)">
              ✎ Editar resumo
            </button>
            <button type="button" class="btn btn-danger btn-sm" (click)="remove.emit(summary)">
              Excluir
            </button>
          </div>
        </div>

        <header class="reader-header">
          <div class="breadcrumb">
            <span class="disc-pill" [style.background]="summary.disciplineColorHex + '1a'" [style.color]="summary.disciplineColorHex">
              <span class="dot" [style.background]="summary.disciplineColorHex"></span>
              {{ summary.disciplineName }}
            </span>
            <span aria-hidden="true">/</span>
            <span class="lesson-label">{{ summary.lessonTitle }}</span>
          </div>

          <h1 id="reader-title" class="reader-title">{{ summary.title }}</h1>

          <div class="meta-bar">
            @if (summary.sourceType !== 'MANUAL') {
              <span class="badge badge-ai">
                ✦ Assistente IA
                @if (summary.sourceType === 'FILE_AI' && summary.sourceFilename) {
                  · {{ summary.sourceFilename }}
                } @else if (summary.sourceType === 'TOPIC_AI') {
                  · Por Tema
                }
              </span>
            } @else {
              <span class="badge badge-manual">Manual</span>
            }

            <span>{{ summary.wordCount }} palavras · {{ summary.readingMinutes }} min de leitura</span>
            <span>Atualizado em {{ summary.updatedAt | date:'dd/MM/yyyy HH:mm' }}</span>

            @if (summary.promptTokens || summary.replyTokens) {
              <span class="tokens-badge" title="Observabilidade Senior Content Generator">
                Tokens: {{ (summary.promptTokens ?? 0) + (summary.replyTokens ?? 0) }}
                @if (summary.aiModel) { ({{ summary.aiModel }}) }
              </span>
            }
          </div>

          @if (summary.tags.length) {
            <div class="tags-row" aria-label="Palavras-chave do resumo">
              @for (tag of summary.tags; track tag) {
                <button type="button" class="tag-chip" (click)="tagClick.emit(tag)">
                  #{{ tag }}
                </button>
              }
            </div>
          }
        </header>

        <section class="reader-body markdown-body" [innerHTML]="markdown.renderMarkdown(summary.content)"></section>
      </article>
    }
  `,
  styles: [`
    .reader-card {
      background: var(--bg-surface); border: 1px solid var(--border-subtle); border-radius: var(--radius-lg);
      padding: 24px 28px; box-shadow: var(--shadow-sm); max-width: 900px; margin: 0 auto;
    }
    .reader-topbar {
      display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 10px;
      padding-bottom: 14px; border-bottom: 1px solid var(--border-subtle); margin-bottom: 18px;
    }
    .reader-actions { display: flex; gap: 8px; }
    .reader-header { display: flex; flex-direction: column; gap: 12px; margin-bottom: 22px; }
    .breadcrumb { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; font-size: 0.85rem; color: var(--text-muted); }
    .disc-pill { display: inline-flex; align-items: center; gap: 6px; padding: 3px 10px; border-radius: 999px; font-weight: 600; }
    .dot { width: 8px; height: 8px; border-radius: 999px; }
    .lesson-label { font-weight: 500; color: var(--text-secondary); }
    .reader-title { margin: 0; font-size: 1.6rem; line-height: 1.25; color: var(--text-primary); }
    .meta-bar { display: flex; align-items: center; flex-wrap: wrap; gap: 12px; font-size: 0.82rem; color: var(--text-muted); }
    .tokens-badge { font-family: var(--font-mono); font-size: 0.76rem; background: var(--bg-subtle); padding: 2px 8px; border-radius: 4px; }
    .tags-row { display: flex; flex-wrap: wrap; gap: 6px; }
    .reader-body { padding-top: 8px; }
    @media (max-width: 640px) { .reader-card { padding: 16px; } .reader-title { font-size: 1.3rem; } }
  `]
})
export class SummaryReaderComponent {
  readonly markdown = inject(MarkdownService);

  @Input() summary: Summary | null = null;
  @Output() back = new EventEmitter<void>();
  @Output() edit = new EventEmitter<Summary>();
  @Output() remove = new EventEmitter<Summary>();
  @Output() tagClick = new EventEmitter<string>();
}
