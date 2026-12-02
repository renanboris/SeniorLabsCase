import { Injectable, inject } from '@angular/core';
import { DomSanitizer, SafeHtml } from '@angular/platform-browser';
import { marked } from 'marked';
import DOMPurify from 'dompurify';

@Injectable({ providedIn: 'root' })
export class MarkdownService {
  private readonly sanitizer = inject(DomSanitizer);

  constructor() {
    marked.setOptions({
      gfm: true,
      breaks: true
    });
  }

  renderMarkdown(markdown: string): SafeHtml {
    if (!markdown) {
      return '';
    }
    const rawHtml = marked.parse(markdown, { async: false }) as string;
    const cleanHtml = DOMPurify.sanitize(rawHtml, {
      USE_PROFILES: { html: true }
    });
    return this.sanitizer.bypassSecurityTrustHtml(cleanHtml);
  }

  /**
   * Sanitiza snippet de busca Full-Text permitindo apenas a tag <mark> de destaque.
   */
  renderSearchSnippet(snippet: string): SafeHtml {
    if (!snippet) {
      return '';
    }
    const clean = DOMPurify.sanitize(snippet, {
      ALLOWED_TAGS: ['mark'],
      ALLOWED_ATTR: []
    });
    return this.sanitizer.bypassSecurityTrustHtml(clean);
  }
}
