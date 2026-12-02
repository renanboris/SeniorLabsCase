import { TestBed } from '@angular/core/testing';
import { MarkdownService } from './markdown.service';

describe('MarkdownService', () => {
  let service: MarkdownService;

  beforeEach(() => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(MarkdownService);
  });

  it('deve sanitizar scripts maliciosos ao renderizar Markdown', () => {
    const rendered = service.renderMarkdown('## Titulo\n<script>alert(1)</script>Texto seguro') as any;
    const html = String(rendered?.changingThisBreaksApplicationSecurity ?? '');
    expect(html).toContain('Titulo');
    expect(html).toContain('Texto seguro');
    expect(html).not.toContain('<script>');
  });

  it('deve preservar tags <mark> no snippet de busca e remover HTML perigoso', () => {
    const rendered = service.renderSearchSnippet('Estudo de <mark>funções</mark><img src=x onerror=alert(1)>') as any;
    const html = String(rendered?.changingThisBreaksApplicationSecurity ?? '');
    expect(html).toContain('<mark>funções</mark>');
    expect(html).not.toContain('onerror');
  });
});
