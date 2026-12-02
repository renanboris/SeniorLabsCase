-- ============================================================================
-- V3: Grafo de Conhecimento de Estudos (Study Knowledge Graph no PostgreSQL)
-- Conecta Conceitos extraidos pela IA <-> Resumos <-> Aulas <-> Disciplinas
-- ============================================================================

CREATE TABLE concepts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name            VARCHAR(120) NOT NULL,
    normalized_name VARCHAR(120) NOT NULL,
    category        VARCHAR(60) NOT NULL DEFAULT 'CONCEITO',
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_concepts_normalized_name UNIQUE (normalized_name)
);

CREATE TABLE summary_concepts (
    summary_id UUID NOT NULL REFERENCES summaries(id) ON DELETE CASCADE,
    concept_id UUID NOT NULL REFERENCES concepts(id) ON DELETE CASCADE,
    weight     DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    PRIMARY KEY (summary_id, concept_id)
);

CREATE INDEX idx_summary_concepts_concept_id ON summary_concepts(concept_id);

CREATE TABLE concept_edges (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    source_concept_id UUID NOT NULL REFERENCES concepts(id) ON DELETE CASCADE,
    target_concept_id UUID NOT NULL REFERENCES concepts(id) ON DELETE CASCADE,
    relation_label    VARCHAR(80) NOT NULL DEFAULT 'relaciona-se com',
    summary_id        UUID REFERENCES summaries(id) ON DELETE CASCADE,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_concept_edges_no_self CHECK (source_concept_id <> target_concept_id)
);

CREATE UNIQUE INDEX uq_concept_edges_triple
    ON concept_edges(source_concept_id, target_concept_id, relation_label);
CREATE INDEX idx_concept_edges_source ON concept_edges(source_concept_id);
CREATE INDEX idx_concept_edges_target ON concept_edges(target_concept_id);
