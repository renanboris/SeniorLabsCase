-- ============================================================================
-- V1: Schema Core - Disciplinas, Aulas (1:N), Resumos (1:1), Tags (N:N) e Jobs IA
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS pgcrypto;

CREATE TABLE disciplines (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(120) NOT NULL,
    description TEXT,
    color_hex   VARCHAR(7) NOT NULL DEFAULT '#0D9488',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_disciplines_name UNIQUE (name)
);

CREATE TABLE lessons (
    id            UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    discipline_id UUID NOT NULL REFERENCES disciplines(id) ON DELETE CASCADE,
    title         VARCHAR(180) NOT NULL,
    lesson_order  INTEGER NOT NULL DEFAULT 1,
    lesson_date   DATE,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_lessons_discipline_id ON lessons(discipline_id);

CREATE TABLE summaries (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id       UUID NOT NULL REFERENCES lessons(id) ON DELETE CASCADE,
    title           VARCHAR(200) NOT NULL,
    content         TEXT NOT NULL,
    source_type     VARCHAR(24) NOT NULL DEFAULT 'MANUAL',
    source_filename VARCHAR(255),
    word_count      INTEGER NOT NULL DEFAULT 0,
    char_count      INTEGER NOT NULL DEFAULT 0,
    reading_minutes INTEGER NOT NULL DEFAULT 1,
    prompt_tokens   INTEGER,
    reply_tokens    INTEGER,
    ai_model        VARCHAR(80),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    -- Requisito explicito do case: "Uma aula pode ter um resumo" (1:1)
    CONSTRAINT uq_summaries_lesson_id UNIQUE (lesson_id),
    CONSTRAINT chk_summaries_source_type CHECK (source_type IN ('MANUAL', 'FILE_AI', 'TOPIC_AI'))
);

CREATE INDEX idx_summaries_updated_at ON summaries(updated_at DESC);
CREATE INDEX idx_summaries_char_count ON summaries(char_count DESC);

CREATE TABLE tags (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name       VARCHAR(64) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tags_name UNIQUE (name)
);

CREATE TABLE summary_tags (
    summary_id UUID NOT NULL REFERENCES summaries(id) ON DELETE CASCADE,
    tag_id     UUID NOT NULL REFERENCES tags(id) ON DELETE CASCADE,
    PRIMARY KEY (summary_id, tag_id)
);

CREATE INDEX idx_summary_tags_tag_id ON summary_tags(tag_id);

CREATE TABLE ai_generation_jobs (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id          UUID REFERENCES lessons(id) ON DELETE SET NULL,
    mode               VARCHAR(24) NOT NULL,
    status             VARCHAR(24) NOT NULL DEFAULT 'PENDING',
    progress_pct       INTEGER NOT NULL DEFAULT 0,
    stage_label        VARCHAR(160) NOT NULL DEFAULT 'Na fila de processamento',
    strategy           VARCHAR(32),
    suggested_title    VARCHAR(200),
    result_markdown    TEXT,
    suggested_tags     TEXT,
    extracted_concepts TEXT,
    prompt_tokens      INTEGER NOT NULL DEFAULT 0,
    reply_tokens       INTEGER NOT NULL DEFAULT 0,
    latency_ms         BIGINT NOT NULL DEFAULT 0,
    ai_model           VARCHAR(80),
    error_message      TEXT,
    created_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    completed_at       TIMESTAMPTZ,
    CONSTRAINT chk_ai_jobs_mode CHECK (mode IN ('FILE_SUMMARY', 'TOPIC_GENERATION')),
    CONSTRAINT chk_ai_jobs_status CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED', 'CANCELLED'))
);

CREATE INDEX idx_ai_jobs_created_at ON ai_generation_jobs(created_at DESC);
