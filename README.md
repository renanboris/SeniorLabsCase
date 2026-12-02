# Resume AI — Espaço de Estudos Inteligente (Case Fullstack SeniorLabs)

Aplicação **FullStack** para organização de estudos (**Disciplinas → Aulas → Resumos com Tags**) integrada ao **Content Generator (iAssist / Senior X)**, com extração de arquivos **PDF, DOCX e TXT** no backend, busca **Full-Text nativa em português**, sumarização assíncrona de documentos extensos (**até 100 páginas em ≤ 20s**) e **Mapa de Conhecimento Interativo (Grafo de Estudos)**.

---

## Prévia da Interface (Minimalista Dark / Light)

### Home Minimalista (Dark Theme padrão + toggle Light)
![Home minimalista do Resume AI](docs/screenshots/01-workspace-busca.png)

### Estúdio IA — Wizard em 3 Etapas (Origem → Disciplina e Aula → Documento)
![Estúdio IA com Wizard em 3 etapas no padrão Grok](docs/screenshots/02-estudio-pdf-ia.png)

### Mapa de Conhecimento Interativo (Grafo de Estudos)
![Mapa de Conhecimento Interativo](docs/screenshots/03-mapa-conhecimento-grafo.png)

---

## Principais Funcionalidades e Diferenciais

- **Espaço de Estudo (CRUD Completo):**
  - Gestão de **Disciplinas**, **Aulas** (`1:N`) e **Resumos** (`1:1` por aula com confirmação de substituição) + esquema completo de **Tags** normalizadas.
- **Upload & Extração Segura no Backend:**
  - Suporte a **PDF, DOCX e TXT** via **Apache Tika** com validação de tipo real (*magic bytes*), higienização de ruído tipográfico e **pré-visualização editável** antes de enviar para a IA.
- **Assistente Inteligente (Senior Content Generator / iAssist):**
  - **Resumo Inteligente de Arquivo:** roteamento adaptativo automático entre **Single-Shot** (documentos curtos/médios até ~14k tokens) e **Map-Reduce Paralelo via Java 21 Virtual Threads (`JEP 444`)** para apostilas de até **100 páginas**.
  - **Geração por Tópico/Tema:** cria resumos didáticos em Markdown (`pt-BR`) a partir de qualquer tema livre, sugerindo título, tags e conceitos.
  - **Processamento Assíncrono (`202 Accepted` + Polling):** progresso granular por estágio, cancelamento e telemetria real de `promptTokens`, `replyTokens` e latência.
- **Busca & Organização Avançada (PostgreSQL 16):**
  - Busca Full-Text nativa em português (`unaccent` + `portuguese_stem` + índice **GIN** com pesos `A` título, `B` tags, `C` conteúdo + trigramas `pg_trgm`).
  - Filtros combináveis por **disciplina**, **aula** e **tags**; ordenação por **data**, **relevância (`ts_rank_cd`)** e **tamanho (`char_count`)** com trechos destacados (`ts_headline`).
- **Inovação P&I — Mapa de Conhecimento Interativo (Grafo de Estudos):**
  - A cada resumo gerado, a saída estruturada extrai **conceitos-chave** e **relações semânticas**, persistidos no próprio PostgreSQL e exibidos em um grafo interativo onde clicar em um conceito permite filtrar aulas ou gerar um novo resumo com IA sob demanda.
- **Segurança, Observabilidade e Acessibilidade:**
  - Zero exposição de API Key / `accessKey` / `secret` no frontend (100% encapsulado no backend com `SeniorAuthTokenManager` + refresh automático em `401`).
  - **Rate Limiting por IP (`Bucket4j`)** nos endpoints de IA (`X-Rate-Limit-Remaining` e HTTP `429`).
  - Tratamento global **RFC 7807 (`ProblemDetail`)**, logs com Correlation ID (`X-Request-Id`), documentação interativa **Swagger / OpenAPI 3** e UI acessível **WCAG 2.1 AA** (100% `pt-BR`, navegação por teclado, skip link, atalho `/` para busca e `aria-live`).

---

## Benchmark Real de Performance (API `homologx` da Senior)

Validado empiricamente contra `platform-homologx.senior.com.br/t/senior-x/platform/iassist/api/latest/completions` (`LiveSeniorBenchmarkTest` e auditoria real de PDF):

| Cenário | Volume Medido | Estratégia | Latência Total | Meta Opcional |
| :--- | :--- | :--- | :---: | :---: |
| Apostila real de 24 páginas (`Manual Completo de Lógica de Programação.pdf`) | **13.112** `promptTokens` / **1.093** `replyTokens` | `SINGLE_SHOT` (com pré-aquecimento do token no startup) | **7,71 s** *(8,55 s c/ polling)* | **≤ 20 s** ✅ |
| Apostila sintética de 100 páginas (~38k palavras) | **58.482** `promptTokens` / **2.412** `replyTokens` | `MAP_REDUCE_PARALLEL` (4 blocos em 1 onda via Virtual Threads + Reduce) | **11,71 s** *(incl. login)* | **≤ 20 s** ✅ |

---

## Arquitetura do Projeto

```mermaid
flowchart LR
    UI["Angular 19 (Standalone + Signals + Grafo SVG)"] -->|"/api/v1/*"| API["Spring Boot 3.4 / Java 21 (Virtual Threads)"]
    API --> TIKA["Apache Tika (PDF/DOCX/TXT)"]
    API --> PG["PostgreSQL 16 (FTS pt-BR + GIN + Grafo)"]
    API --> AI["Orquestrador IA (Single-Shot / Map-Reduce + Bucket4j)"]
    AI -->|"Bearer Token Cache (jsonToken)"| SENIOR["Senior X Bridge + iAssist Completions"]
```

### Estrutura do Monorepo

```text
.
├── backend/                  # Spring Boot 3.4 + Java 21 + JdbcClient + Flyway + Apache Tika + Swagger
├── frontend/                 # Angular 19 + Standalone Components + Signals + Nginx Reverse Proxy
├── docs/
│   ├── adr/                  # 4 Architecture Decision Records (Stack, IA Map-Reduce, Postgres FTS/Grafo, Segurança)
│   └── screenshots/          # Capturas atualizadas da interface Dark/Light e Grafo
├── .github/workflows/ci.yml  # CI automatizado (Maven Tests + Angular Build & Tests)
├── docker-compose.yml        # Sobe PostgreSQL 16 + Backend + Frontend em 1 comando
├── docker-compose.dev.yml    # Sobe apenas PostgreSQL 16 para desenvolvimento local
├── docker-compose.prod.yml   # Override endurecido para deploy em VPS Linux
└── .env.example              # Template de variáveis de ambiente (sem secrets)
```

---

## Como Executar

### 1. Configurar variáveis de ambiente
Copie o template e preencha suas credenciais do Senior X (`accessKey` e `secret`):

```bash
cp .env.example .env
```

> **Dicas rápidas:**
> - O banco inicia **vazio por padrão** (`APP_SEED_DEMO_DATA=false`). Caso queira carregar disciplinas, aulas e resumos demonstrativos automaticamente, defina `APP_SEED_DEMO_DATA=true` no `.env`.
> - Caso queira testar sem credenciais da Senior, defina `AI_PROVIDER_MODE=mock` no `.env`.

### 2. Execução Completa em 1 Comando (Docker — Recomendado)

```bash
docker compose up --build
```

Após subir os containers:
- **Aplicação Web (Angular):** http://localhost:4200
- **Documentação API (Swagger UI):** http://localhost:4200/swagger-ui.html (ou http://localhost:8080/swagger-ui.html)
- **Health Check:** http://localhost:8080/actuator/health

### 3. Execução Local para Desenvolvimento (Sem Docker no App)

**Pré-requisitos:** JDK 21, Node.js 22+ e PostgreSQL 16 (pode subir apenas o banco com `docker compose -f docker-compose.dev.yml up -d`).

**Backend (Spring Boot 3.4):**
```bash
cd backend
./mvnw spring-boot:run   # No Windows: .\mvnw.cmd spring-boot:run
```

**Frontend (Angular 19 com proxy `/api` → `:8080`):**
```bash
cd frontend
npm install
npm start
```

### 4. Deploy em VPS Linux (Live Demo)

```bash
cp .env.example .env   # preencha credenciais e senhas fortes
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```
*(No override de produção, o PostgreSQL e a porta 8080 não são expostos externamente — apenas o Nginx proxy na porta 80, pronto para TLS via Caddy/Certbot — e o Rate Limiting de IA é endurecido para 10 requisições por IP a cada 15 min).*

---

## Endpoints Principais da API

Documentação interativa completa em `/swagger-ui.html` e OpenAPI JSON em `/api-docs`.

| Recurso | Método & Rota | Descrição |
| :--- | :--- | :--- |
| **Disciplinas** | `GET/POST /api/v1/disciplines`, `PUT/DELETE /api/v1/disciplines/{id}` | CRUD completo de disciplinas |
| **Aulas** | `GET/POST /api/v1/lessons`, `PUT/DELETE /api/v1/lessons/{id}` | CRUD de aulas (1:N por disciplina) |
| **Resumos & Busca** | `GET /api/v1/summaries?q=&disciplineId=&lessonId=&tags=&sortBy=&sortDir=` | Busca Full-Text pt-BR, filtros e ordenação (`date`, `relevance`, `size`) |
| **Resumos CRUD** | `POST/GET/PUT/DELETE /api/v1/summaries/{id}` | Cadastro `1:1` por aula com tags e sincronização do grafo |
| **Tags** | `GET /api/v1/tags` | Listagem de tags com contagem de resumos |
| **Extração** | `POST /api/v1/files/extract` (`multipart/form-data`) | Extração de PDF, DOCX e TXT no backend com métricas |
| **IA (Assíncrono)** | `POST /api/v1/ai/jobs/summarize-text` · `POST /api/v1/ai/jobs/generate-topic` | Inicia geração assíncrona (`202 Accepted` + Rate Limit) |
| **IA (Polling/Status)** | `GET /api/v1/ai/jobs/{id}` · `POST /api/v1/ai/jobs/{id}/cancel` · `GET /api/v1/ai/status` | Progresso em tempo real, cancelamento e saúde do motor |
| **Grafo** | `GET /api/v1/graph?disciplineId=` | Nós e arestas do Grafo de Conhecimento |

---

## Testes Automatizados

### Backend (JUnit 5 + WireMock + Testcontainers PostgreSQL 16)
```bash
cd backend
./mvnw test
```
Cobre (**26 testes executados por padrão + 1 benchmark opcional**):
- `FileExtractionServiceTest`: extração real de **PDF** (incluindo contagem real de páginas via metadado `xmpTPg:NPages`, remoção de rodapés e reconstrução de parágrafos), **DOCX** e **TXT** (UTF-8 e fallback ANSI/Windows-1252), validação MIME e higienização.
- `GlobalExceptionHandlerTest`: mapeamento RFC 7807 para erros nativos do Spring (`405`, `415`, `400` multipart/JSON/UUID) e exposição da primeira mensagem de campo no `detail` de validação.
- `TextChunkerAndParserTest`: segmentação de 100 páginas, parser JSON estruturado, recuperação resiliente de JSON truncado (incluindo relações do grafo) e fallback Markdown.
- `SeniorContentGeneratorClientTest`: contrato `loginWithKey` (`jsonToken` aninhado), UTF-8 sem *mojibake*, renovação automática em `401` e retry backoff em `503` (via **WireMock**).
- `AiOrchestrationServiceTest`: Single-Shot e Map-Reduce paralelo com Virtual Threads.
- `AiRateLimiterTest`: controle de cota Token Bucket, headers `X-Rate-Limit-Remaining`/`Retry-After` e blindagem anti-spoofing de `X-Forwarded-For`.
- `StudyApiIntegrationTest`: CRUD completo, unicidade case/accent-insensitive de disciplina, regra `1:1`, preservação de conceitos no Grafo após edição manual, busca FTS `pt-BR` com relevância/tamanho, interseção `AND` de múltiplas tags sem acento, grafo, Job assíncrono e erros `404`/`405` em PostgreSQL 16 real (via **Testcontainers** — requer Docker ativo; pulado automaticamente quando não há Docker local, mas sempre executado no CI).
- `LiveSeniorBenchmarkTest` *(opcional)*: rode com `RUN_LIVE_SENIOR_BENCHMARK=true` e credenciais no ambiente para validar 100 páginas em ≤ 20s contra `homologx`.

### Frontend (Angular 19 + Karma/Jasmine — 13/13 testes)
```bash
cd frontend
npm test -- --watch=false --browsers=ChromeHeadless
```
Cobre fluxo inicial (Home + Dark/Light theme), criação/edição de aulas preservando metadados, ordenação na busca, reabertura do Estúdio com aula pré-selecionada, tratamento de falha de rede no polling, retry sem duplicar disciplina/aula e navegação completa do Wizard em 3 etapas.

---

## Decisões Arquiteturais (ADRs)

- [ADR 001 — Stack Principal e Spring Boot "Cristalino" (JdbcClient + Records + Tika)](docs/adr/001-stack-spring-angular-postgres.md)
- [ADR 002 — Orquestração Adaptativa de IA (Single-Shot + Map-Reduce com Virtual Threads)](docs/adr/002-ai-orchestration-mapreduce-virtual-threads.md)
- [ADR 003 — PostgreSQL Full-Text Search em Português e Grafo de Conhecimento Unificado](docs/adr/003-postgresql-fts-and-knowledge-graph.md)
- [ADR 004 — Segurança da Integração Senior X, Gestão de Token e Rate Limiting](docs/adr/004-security-auth-token-and-rate-limiting.md)
