package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TextChunkerAndParserTest {

    private final TextChunker chunker = new TextChunker();
    private final StructuredAiResponseParser parser = new StructuredAiResponseParser(new ObjectMapper());

    @Test
    void shouldRespectMaxChunksBudgetFor100PageDocumentWhilePreservingBeginningAndEnd() {
        StringBuilder doc = new StringBuilder();
        doc.append("CAPITULO 1 - INTRODUCAO INICIAL DO LIVRO.\n\n");
        for (int i = 0; i < 400; i++) {
            doc.append("Paragrafo ").append(i)
                    .append(": Discussao detalhada sobre engenharia de software, LLMs, processamento paralelo e otimizacao de sistemas distribuidos em larga escala.\n\n");
        }
        doc.append("CAPITULO FINAL - CONCLUSAO E REFERENCIAS CHAVE.");

        List<String> chunks = chunker.chunk(doc.toString(), 4000, 6);

        assertThat(chunks).hasSizeLessThanOrEqualTo(6);
        assertThat(chunks.getFirst()).contains("INTRODUCAO INICIAL");
        assertThat(chunks.getLast()).contains("CAPITULO FINAL");
    }

    @Test
    void shouldParseCleanStructuredJsonWithGraphMetadata() {
        String raw = """
                {
                  "title": "Derivadas e Taxa de Variacao",
                  "summaryMarkdown": "## Visao Geral\\nTexto didatico.",
                  "tags": ["#Calculo", "Derivadas ", "calculo"],
                  "concepts": ["Derivada", "Limite"],
                  "relations": [{"source": "Limite", "target": "Derivada", "label": "define"}]
                }
                """;

        var parsed = parser.parse(raw, "Fallback");

        assertThat(parsed.title()).isEqualTo("Derivadas e Taxa de Variacao");
        assertThat(parsed.summaryMarkdown()).contains("## Visao Geral");
        assertThat(parsed.tags()).containsExactly("calculo", "derivadas");
        assertThat(parsed.concepts()).containsExactly("Derivada", "Limite");
        assertThat(parsed.relations()).hasSize(1);
        assertThat(parsed.relations().getFirst().label()).isEqualTo("define");
    }

    @Test
    void shouldParseJsonWrappedInMarkdownCodeFence() {
        String raw = """
                ```json
                {
                  "title": "PostgreSQL FTS",
                  "summaryMarkdown": "## Resumo\\nUso de GIN e tsvector.",
                  "tags": ["postgres", "fts"],
                  "concepts": ["PostgreSQL"],
                  "relations": []
                }
                ```
                """;

        var parsed = parser.parse(raw, "Fallback");
        assertThat(parsed.title()).isEqualTo("PostgreSQL FTS");
        assertThat(parsed.tags()).containsExactly("postgres", "fts");
    }

    @Test
    void shouldGracefullyFallbackToPlainMarkdownWhenLlmDoesNotReturnJson() {
        String raw = "## Resumo da Aula\n\nConteudo em Markdown puro retornado sem JSON.";
        var parsed = parser.parse(raw, "Titulo Padrao");

        assertThat(parsed.title()).isEqualTo("Titulo Padrao");
        assertThat(parsed.summaryMarkdown()).contains("## Resumo da Aula");
        assertThat(parsed.tags()).contains("resumo-ia");
    }

    @Test
    void shouldRecoverTitleTagsAndCleanMarkdownFromTruncatedJson() {
        String truncated = """
                {
                  "title": "Limites e Continuidade",
                  "tags": ["limites", "calculo"],
                  "concepts": ["Limite", "Continuidade"],
                  "relations": [{"source": "Limite", "target": "Continuidade", "label": "define"}],
                  "summaryMarkdown": "## Visão Geral\\n\\nO limite descreve o comportamento de uma função próximo a um ponto.""";

        var parsed = parser.parse(truncated, "Fallback");

        assertThat(parsed.title()).isEqualTo("Limites e Continuidade");
        assertThat(parsed.tags()).containsExactly("limites", "calculo");
        assertThat(parsed.concepts()).containsExactly("Limite", "Continuidade");
        assertThat(parsed.relations()).hasSize(1);
        assertThat(parsed.relations().getFirst().label()).isEqualTo("define");
        assertThat(parsed.summaryMarkdown()).startsWith("## Visão Geral\n\nO limite descreve");
        assertThat(parsed.summaryMarkdown()).doesNotContain("\"summaryMarkdown\"");
    }
}
