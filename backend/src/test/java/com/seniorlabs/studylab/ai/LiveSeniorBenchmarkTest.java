package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Benchmark opcional contra o endpoint real de homologacao da Senior (ativado via RUN_LIVE_SENIOR_BENCHMARK=true).
 * Valida o SLA opcional do case: documento de ~100 paginas resumido em <= 20 segundos.
 */
@EnabledIfEnvironmentVariable(named = "RUN_LIVE_SENIOR_BENCHMARK", matches = "true")
class LiveSeniorBenchmarkTest {

    @Test
    void shouldSummarize100PageDocumentUnder20SecondsAgainstRealSeniorApi() {
        String accessKey = System.getenv("SENIOR_ACCESS_KEY");
        String secret = System.getenv("SENIOR_SECRET");
        assertThat(accessKey).as("SENIOR_ACCESS_KEY deve estar definido").isNotBlank();
        assertThat(secret).as("SENIOR_SECRET deve estar definido").isNotBlank();

        var props = new AppProperties(
                "http://localhost:4200",
                false,
                new AppProperties.SeniorProperties(
                        "https://platform-homologx.senior.com.br/t/senior.com.br/bridge/1.0/anonymous/rest/platform/authentication/actions/loginWithKey",
                        "https://platform-homologx.senior.com.br/t/senior-x/platform/iassist/api/latest/completions",
                        accessKey,
                        secret,
                        "iassistinterno"
                ),
                new AppProperties.AiProperties(
                        "senior", "AZURE_OPEN_AI", "gpt-4o-mini", 0.3, 2200, 30, 4,
                        14000, 15000, 4, 20, 15
                )
        );

        var mapper = new ObjectMapper();
        var tokenManager = new SeniorAuthTokenManager(props, mapper);
        var client = new SeniorContentGeneratorClient(props, tokenManager, mapper);
        var orchestrator = new AiOrchestrationService(
                props, client, new MockContentGeneratorClient(), new TextChunker(), new StructuredAiResponseParser(mapper)
        );

        // ~100 paginas (~38.000 palavras) de conteudo tecnico estruturado em pt-BR
        StringBuilder doc = new StringBuilder();
        String[] topics = {
                "Arquitetura de Microsservicos e Clean Architecture em sistemas corporativos como ERPs modernos exigem separacao clara entre dominio e infraestrutura.",
                "Bancos de dados relacionais como PostgreSQL oferecem busca Full-Text nativa com stemming em portugues, indices GIN e trigramas para alta performance.",
                "Engenharia de IA aplicada combina gerenciamento de janela de contexto, chunking semantico, paralelismo Map-Reduce com Virtual Threads e observabilidade de tokens.",
                "Seguranca em APIs de IA exige proxy no backend, protecao de credenciais via variaveis de ambiente, renovacao automatica de tokens JWT e rate limiting por IP.",
                "Grafos de conhecimento conectam conceitos interdisciplinares por meio de nos e arestas semanticas direcionadas, potencializando revisao ativa e descoberta de lacunas."
        };
        for (int page = 1; page <= 100; page++) {
            doc.append("## Pagina ").append(page).append("\n\n");
            for (int p = 0; p < 16; p++) {
                doc.append(topics[(page + p) % topics.length]).append(" ")
                        .append("Nesta secao da pagina ").append(page)
                        .append(" analisamos trade-offs de latencia, throughput, consistencia e experiencia do usuario em aplicacoes web acessiveis.\n\n");
            }
        }

        long start = System.currentTimeMillis();
        var result = orchestrator.summarizeText(
                doc.toString(),
                "Engenharia de Software e IA",
                "Apostila Completa (100 paginas)",
                "COMPLETO",
                (pct, stage) -> System.out.printf("[%3d%%] %s%n", pct, stage),
                () -> false
        );
        long elapsedMs = System.currentTimeMillis() - start;

        System.out.printf("=== LIVE BENCHMARK 100 PAGINAS ===%nStrategy: %s | Latency: %d ms (%.2fs) | PromptTokens: %d | ReplyTokens: %d | Tags: %s | Concepts: %s%n",
                result.strategy(), elapsedMs, elapsedMs / 1000.0, result.promptTokens(), result.replyTokens(),
                result.output().tags(), result.output().concepts());

        assertThat(result.strategy()).isEqualTo("MAP_REDUCE_PARALLEL");
        assertThat(result.output().summaryMarkdown()).isNotBlank();
        assertThat(result.output().tags()).isNotEmpty();
        assertThat(elapsedMs).as("Meta opcional do case: <= 20 segundos para 100 paginas").isLessThanOrEqualTo(20_000L);
    }
}
