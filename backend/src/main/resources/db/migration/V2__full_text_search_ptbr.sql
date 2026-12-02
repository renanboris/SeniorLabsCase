-- ============================================================================
-- V2: Busca Full-Text Nativa em Portugues (unaccent + pg_trgm + tsvector GIN)
-- ============================================================================

CREATE EXTENSION IF NOT EXISTS unaccent;
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Configuracao de busca em portugues sem acentos ("funcao" encontra "Funcoes")
CREATE TEXT SEARCH CONFIGURATION pt_unaccent (COPY = portuguese);
ALTER TEXT SEARCH CONFIGURATION pt_unaccent
    ALTER MAPPING FOR hword, hword_part, word
    WITH unaccent, portuguese_stem;

-- Coluna de vetor de busca com pesos: A (titulo), B (tags), C (conteudo)
ALTER TABLE summaries
    ADD COLUMN search_vector tsvector,
    ADD COLUMN tags_text TEXT NOT NULL DEFAULT '';

CREATE OR REPLACE FUNCTION refresh_summary_search_vector(p_summary_id UUID)
RETURNS VOID AS $$
DECLARE
    v_tags TEXT;
BEGIN
    SELECT COALESCE(string_agg(t.name, ' '), '')
      INTO v_tags
      FROM summary_tags st
      JOIN tags t ON t.id = st.tag_id
     WHERE st.summary_id = p_summary_id;

    UPDATE summaries
       SET tags_text = v_tags,
           search_vector =
               setweight(to_tsvector('pt_unaccent', COALESCE(title, '')), 'A') ||
               setweight(to_tsvector('pt_unaccent', COALESCE(v_tags, '')), 'B') ||
               setweight(to_tsvector('pt_unaccent', COALESCE(content, '')), 'C')
     WHERE id = p_summary_id;
END;
$$ LANGUAGE plpgsql;

-- Trigger automatico ao inserir/atualizar resumo
CREATE OR REPLACE FUNCTION trg_summaries_search_vector_fn()
RETURNS TRIGGER AS $$
BEGIN
    NEW.search_vector :=
        setweight(to_tsvector('pt_unaccent', COALESCE(NEW.title, '')), 'A') ||
        setweight(to_tsvector('pt_unaccent', COALESCE(NEW.tags_text, '')), 'B') ||
        setweight(to_tsvector('pt_unaccent', COALESCE(NEW.content, '')), 'C');
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_summaries_search_vector
    BEFORE INSERT OR UPDATE OF title, content, tags_text ON summaries
    FOR EACH ROW EXECUTE FUNCTION trg_summaries_search_vector_fn();

-- Trigger automatico ao alterar tags vinculadas ao resumo
CREATE OR REPLACE FUNCTION trg_summary_tags_refresh_fn()
RETURNS TRIGGER AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        PERFORM refresh_summary_search_vector(OLD.summary_id);
        RETURN OLD;
    ELSE
        PERFORM refresh_summary_search_vector(NEW.summary_id);
        RETURN NEW;
    END IF;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_summary_tags_refresh
    AFTER INSERT OR DELETE ON summary_tags
    FOR EACH ROW EXECUTE FUNCTION trg_summary_tags_refresh_fn();

-- Funcao wrapper IMMUTABLE para permitir indice GIN trigram sem acentos
CREATE OR REPLACE FUNCTION immutable_unaccent(text)
RETURNS text AS $$
    SELECT public.unaccent('public.unaccent', $1);
$$ LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT;

-- Indices GIN (Full-Text) e Trigram (tolerancia a erros de digitacao no titulo)
CREATE INDEX idx_summaries_search_vector ON summaries USING GIN (search_vector);
CREATE INDEX idx_summaries_title_trgm ON summaries USING GIN (lower(immutable_unaccent(title)) gin_trgm_ops);
