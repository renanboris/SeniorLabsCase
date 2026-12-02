import { Component, EventEmitter, HostListener, Input, Output } from '@angular/core';
import { CommonModule } from '@angular/common';
import { A11yModule } from '@angular/cdk/a11y';

/**
 * Dialogo de confirmacao acessivel (WCAG 2.1 AA: role="alertdialog", focus trap CDK A11y e tecla Escape).
 * Substitui window.confirm() bloqueante do navegador.
 */
@Component({
  selector: 'app-confirm-dialog',
  standalone: true,
  imports: [CommonModule, A11yModule],
  template: `
    @if (open) {
      <div class="dialog-backdrop" (click)="cancel.emit()">
        <div
          class="dialog-card"
          role="alertdialog"
          aria-modal="true"
          aria-labelledby="confirm-dialog-title"
          aria-describedby="confirm-dialog-desc"
          cdkTrapFocus
          [cdkTrapFocusAutoCapture]="true"
          (click)="$event.stopPropagation()">
          <h2 id="confirm-dialog-title" class="dialog-title">{{ title }}</h2>
          <p id="confirm-dialog-desc" class="dialog-desc">{{ message }}</p>
          <div class="dialog-actions">
            <button type="button" class="btn btn-secondary" (click)="cancel.emit()">
              Cancelar
            </button>
            <button type="button" class="btn btn-danger" (click)="confirm.emit()">
              {{ confirmLabel }}
            </button>
          </div>
        </div>
      </div>
    }
  `,
  styles: [`
    .dialog-backdrop {
      position: fixed; inset: 0; z-index: 120;
      background: rgba(15, 23, 42, 0.55);
      display: grid; place-items: center; padding: 16px;
    }
    .dialog-card {
      width: 100%; max-width: 440px;
      background: var(--bg-surface); border: 1px solid var(--border-subtle);
      border-radius: var(--radius-lg); padding: 22px 24px;
      box-shadow: var(--shadow-lg); display: flex; flex-direction: column; gap: 12px;
    }
    .dialog-title { margin: 0; font-size: 1.12rem; color: var(--text-primary); }
    .dialog-desc { margin: 0; font-size: 0.92rem; color: var(--text-secondary); line-height: 1.55; }
    .dialog-actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 8px; }
  `]
})
export class ConfirmDialogComponent {
  @Input() open = false;
  @Input() title = 'Confirmar ação';
  @Input() message = '';
  @Input() confirmLabel = 'Excluir';

  @Output() confirm = new EventEmitter<void>();
  @Output() cancel = new EventEmitter<void>();

  @HostListener('window:keydown.escape')
  onEsc(): void {
    if (this.open) {
      this.cancel.emit();
    }
  }
}
