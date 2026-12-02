package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class AiOrchestrationServiceTest {

    @Test
    void shouldUseSingleShotForShortDocuments() {
        var props = buildProps(12000, 4000, 6);
        AtomicInteger callCount = new AtomicInteger(0);
        ContentGeneratorPort spy = (prompt, opts) -> {
            callCount.incrementAndGet();
            return new MockContentGeneratorClient().complete(prompt, opts);
        };

        var service = new AiOrchestrationService(
                props, spy, spy, new TextChunker(), new StructuredAiResponseParser(new ObjectMapper())
        );

        List<String> stages = new ArrayList<>();
        var result = service.summarizeText(
                "Texto curto de aula sobre Funcoes Lineares e Quadraticas com exemplos.",
                "Matemática",
                "Aula 01",
                "COMPLETO",
                (pct, stage) -> stages.add(stage),
                () -> false
        );

        assertThat(result.strategy()).isEqualTo("SINGLE_SHOT");
        assertThat(callCount.get()).isEqualTo(1);
        assertThat(result.output().summaryMarkdown()).contains("Visao Geral");
        assertThat(result.output().concepts()).isNotEmpty();
        assertThat(stages).isNotEmpty();
    }

    @Test
    void shouldUseParallelMapReduceForLargeDocumentsAndAggregateTokens() {
        // Threshold reduzido para exercitar Map-Reduce em teste rapido
        var props = buildProps(500, 600, 4);
        AtomicInteger callCount = new AtomicInteger(0);
        ContentGeneratorPort spy = (prompt, opts) -> {
            callCount.incrementAndGet();
            return new MockContentGeneratorClient().complete(prompt, opts);
        };

        var service = new AiOrchestrationService(
                props, spy, spy, new TextChunker(), new StructuredAiResponseParser(new ObjectMapper())
        );

        String bigText = ("Paragrafo extenso explicando fundamentos de sistemas distribuidos, replicacao, consenso e grafos de conhecimento.\n\n").repeat(80);
        var result = service.summarizeText(
                bigText,
                "Engenharia de Software",
                "Aula 10",
                "REVISAO",
                (pct, stage) -> {},
                () -> false
        );

        assertThat(result.strategy()).isEqualTo("MAP_REDUCE_PARALLEL");
        // Pelo menos 2 chamadas MAP + 1 chamada REDUCE
        assertThat(callCount.get()).isGreaterThanOrEqualTo(3);
        assertThat(result.promptTokens()).isGreaterThan(500);
        assertThat(result.replyTokens()).isGreaterThan(50);
        assertThat(result.output().relations()).isNotEmpty();
    }

    private AppProperties buildProps(int singleThreshold, int chunkTarget, int maxChunks) {
        return new AppProperties(
                "http://localhost:4200",
                false,
                new AppProperties.SeniorProperties("http://auth", "http://comp", "k", "s", "t"),
                new AppProperties.AiProperties(
                        "mock", "AZURE_OPEN_AI", "gpt-4o-mini", 0.4, 2000, 30, 4,
                        singleThreshold, chunkTarget, maxChunks, 20, 15
                )
        );
    }
}
