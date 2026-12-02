import { Injectable, signal } from '@angular/core';

export type AppTheme = 'dark' | 'light';

@Injectable({ providedIn: 'root' })
export class ThemeService {
  private readonly storageKey = 'studylab-theme';
  readonly theme = signal<AppTheme>('dark');

  constructor() {
    const saved = this.readSavedTheme();
    this.apply(saved);
  }

  toggle(): void {
    this.apply(this.theme() === 'dark' ? 'light' : 'dark');
  }

  apply(next: AppTheme): void {
    this.theme.set(next);
    if (typeof document !== 'undefined') {
      document.documentElement.setAttribute('data-theme', next);
    }
    try {
      localStorage.setItem(this.storageKey, next);
    } catch {
      // ignora se storage estiver bloqueado
    }
  }

  private readSavedTheme(): AppTheme {
    try {
      const stored = localStorage.getItem(this.storageKey);
      if (stored === 'light' || stored === 'dark') {
        return stored;
      }
    } catch {
      // fallback dark padrao estilo Grok
    }
    return 'dark';
  }
}
