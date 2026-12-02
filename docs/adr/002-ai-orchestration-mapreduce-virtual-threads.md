# ADR 002 — Orquestração Adaptativa de IA (Single-Shot + Map-Reduce Paralelo via Virtual Threads)

## Status
Aceito

## Contexto
A aplicação precisa gerar resumos a partir de arquivos de até **100 páginas** com meta de latência **≤ 20 segundos** utilizando o endpoint `iassist/api/latest/completions` da Senior. Além disso, chamadas de IA estão sujeitas a latência variável, expiração de token e erros transientes.

## Decisão
1. **Roteamento adaptativo por orçamento de tokens:**
   - **Single-Shot (≤ 12.000 tokens ≈ 25–30 páginas):** 1 chamada estruturada direta (~2–4s), preservando máxima coesão global.
   - **Map-Reduce Paralelo (> 12.000 tokens, até 100+ páginas):** `TextChunker` segmenta respeitando fronteiras de parágrafo dentro de um orçamento máximo de 6 macro-blocos (preservando início, meio e fim). A fase **Map** dispara os blocos em paralelo usando **Java 21 Virtual Threads (`Executors.newVirtualThreadPerTaskExecutor()`)** limitadas por um `Semaphore(maxConcurrency=4)`; a fase **Reduce** consolida a síntese final estruturada em `pt-BR`.
2. **Processamento Assíncrono (HTTP `202 Accepted` + Polling):** Jobs persistidos em `ai_generation_jobs` reportam progresso real por estágio e suportam cancelamento, eliminando timeouts de HTTP/proxy.
3. **Saída Estruturada (inspirada em System-1/System-2) com Fallback:** Prompts versionados em `resources/prompts/` instruem JSON tipado (`title`, `summaryMarkdown`, `tags`, `concepts`, `relations`) com delimitadores anti-injeção (`<material_estudo>`) e fallback seguro para Markdown puro caso o modelo desvie do schema.
4. **Desacoplamento (Ports & Adapters):** Interface `ContentGeneratorPort` com implementações `SeniorContentGeneratorClient` e `MockContentGeneratorClient`.

## Consequências
- **Positivas:** Documentos de 100 páginas resumidos em ~6–12s (dentro do SLA de ≤ 20s), telemetria completa de `promptTokens`/`replyTokens`/`latencyMs` e testes determinísticos offline.
- **Trade-off:** Polling adiciona chamadas leves a cada ~1s durante o processamento (mitigado por encerramento imediato ao atingir estado terminal).
