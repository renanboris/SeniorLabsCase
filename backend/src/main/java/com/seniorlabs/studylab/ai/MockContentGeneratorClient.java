package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.common.TextMetrics;
import org.springframework.stereotype.Component;

/**
 * Implementacao deterministica (offline) ativada quando `app.ai.mode=mock`.
 * Util para testes automatizados, CI sem secrets e fallback local.
 */
@Component("mockContentGenerator")
public class MockContentGeneratorClient implements ContentGeneratorPort {

    @Override
    public CompletionResult complete(String prompt, CompletionOptions options) {
        long start = System.currentTimeMillis();
        int promptTokens = TextMetrics.estimateTokens(prompt);
        String model = options != null && options.model() != null ? options.model() : "mock-gpt-4o-mini";

        // Se for etapa MAP (nao pede JSON), retorna bullet points sinteticos
        if (prompt.contains("etapa MAP")) {
            String mapText = """
                    - Definicao central do bloco analisado com foco em fundamentos teoricos e aplicacoes.
                    - Conceitos principais identificados: Arquitetura Limpa, Resiliencia e Modelagem de Dados.
                    - Exemplo pratico relevante para revisao rapida.
                    """;
            return new CompletionResult(mapText, promptTokens, TextMetrics.estimateTokens(mapText), model,
                    Math.max(15, System.currentTimeMillis() - start));
        }

        String json = """
                {
                  "title": "Resumo Inteligente Estruturado",
                  "summaryMarkdown": "## Visao Geral\\nEste resumo sintetiza os conceitos essenciais da aula em linguagem clara e objetiva para revisao rapida.\\n\\n## Conceitos-Chave\\n- **Fundamento Teorico:** Define a base conceitual e as propriedades centrais do tema estudado.\\n- **Aplicacao Pratica:** Demonstra como o conceito resolve problemas reais e se conecta a outras aulas.\\n- **Boas Praticas:** Destaca criterios de avaliacao e pontos criticos.\\n\\n## Pontos de Atencao e Exemplos\\n- Revise os casos de borda e compare as definicoes formais com exemplos resolvidos.\\n\\n## Checklist de Revisao\\n- [ ] Consigo explicar o conceito principal com minhas proprias palavras?\\n- [ ] Sei identificar onde aplicar este conhecimento em exercicios praticos?",
                  "tags": ["resumo-ia", "conceitos-chave", "revisao", "estudo"],
                  "concepts": ["Fundamento Teorico", "Aplicacao Pratica", "Revisao Ativa"],
                  "relations": [
                    {"source": "Fundamento Teorico", "target": "Aplicacao Pratica", "label": "fundamenta"},
                    {"source": "Aplicacao Pratica", "target": "Revisao Ativa", "label": "consolida"}
                  ]
                }
                """;
        return new CompletionResult(
                json,
                promptTokens,
                TextMetrics.estimateTokens(json),
                model,
                Math.max(25, System.currentTimeMillis() - start)
        );
    }
}
