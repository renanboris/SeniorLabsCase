package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.ai.ContentGeneratorPort.CompletionOptions;
import com.seniorlabs.studylab.ai.ContentGeneratorPort.CompletionResult;
import com.seniorlabs.studylab.ai.StructuredAiResponseParser.ParsedAiOutput;
import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/**
 * Orquestrador inteligente de sumarizacao e geracao de conteudo:
 * - Single-Shot direto para documentos ate ~12k tokens (~25-30 paginas)
 * - Map-Reduce paralelo usando Java 21 Virtual Threads (JEP 444) para documentos ate 100 paginas em <= 20s
 * - Geracao didatica por topico livre
 */
@Service
public class AiOrchestrationService {

    private static final Logger log = LoggerFactory.getLogger(AiOrchestrationService.class);

    private final AppProperties properties;
    private final ContentGeneratorPort seniorClient;
    private final ContentGeneratorPort mockClient;
    private final TextChunker chunker;
    private final StructuredAiResponseParser parser;

    private final String singlePromptTemplate;
    private final String mapPromptTemplate;
    private final String reducePromptTemplate;
    private final String topicPromptTemplate;

    public AiOrchestrationService(
            AppProperties properties,
            @Qualifier("seniorContentGenerator") ContentGeneratorPort seniorClient,
            @Qualifier("mockContentGenerator") ContentGeneratorPort mockClient,
            TextChunker chunker,
            StructuredAiResponseParser parser
    ) {
        this.properties = properties;
        this.seniorClient = seniorClient;
        this.mockClient = mockClient;
        this.chunker = chunker;
        this.parser = parser;

        this.singlePromptTemplate = loadPrompt("prompts/summarize-single.txt");
        this.mapPromptTemplate = loadPrompt("prompts/summarize-map.txt");
        this.reducePromptTemplate = loadPrompt("prompts/summarize-reduce.txt");
        this.topicPromptTemplate = loadPrompt("prompts/generate-by-topic.txt");
    }

    public OrchestrationResult summarizeText(
            String text,
            String disciplineName,
            String lessonTitle,
            String depth,
            ProgressCallback progress,
            BooleanSupplier isCancelled
    ) {
        long startedAt = System.currentTimeMillis();
        String safeDiscipline = nonBlankOr(disciplineName, "Estudos Gerais");
        String safeLesson = nonBlankOr(lessonTitle, "Aula");
        String safeDepth = normalizeDepth(depth);
        int estimatedTokens = TextMetrics.estimateTokens(text);

        if (estimatedTokens <= properties.ai().singleShotTokenThreshold()) {
            progress.onProgress(25, "Enviando texto ao Senior Content Generator (Single-Shot)...");
            String prompt = render(singlePromptTemplate, Map.of(
                    "disciplineName", safeDiscipline,
                    "lessonTitle", safeLesson,
                    "depth", safeDepth,
                    "content", text
            ));
            CompletionResult res = activeClient().complete(prompt, defaultOptions(properties.ai().maxTokens()));
            checkCancelled(isCancelled);

            progress.onProgress(85, "Estruturando resumo, tags e grafo de conceitos...");
            ParsedAiOutput parsed = parser.parse(res.text(), "Resumo: " + safeLesson);
            long totalLatency = System.currentTimeMillis() - startedAt;

            return new OrchestrationResult(
                    "SINGLE_SHOT",
                    parsed,
                    res.promptTokens(),
                    res.replyTokens(),
                    totalLatency,
                    res.model()
            );
        }

        // Documentos longos (ate 100+ paginas): Map-Reduce Paralelo com Virtual Threads (JEP 444)
        List<String> chunks = chunker.chunk(
                text,
                properties.ai().chunkTargetTokens(),
                properties.ai().maxChunks()
        );
        int totalChunks = chunks.size();
        progress.onProgress(15, "Documento extenso detectado (" + totalChunks + " blocos). Iniciando análise paralela...");

        int maxConcurrency = Math.max(1, properties.ai().maxConcurrency());
        Semaphore semaphore = new Semaphore(maxConcurrency);
        AtomicInteger completedChunks = new AtomicInteger(0);
        AtomicInteger totalPromptTokens = new AtomicInteger(0);
        AtomicInteger totalReplyTokens = new AtomicInteger(0);
        String requestId = MDC.get("requestId");

        List<String> partialSummaries = new ArrayList<>(totalChunks);
        try (ExecutorService virtualExecutor = Executors.newVirtualThreadPerTaskExecutor()) {
            List<CompletableFuture<String>> futures = new ArrayList<>(totalChunks);
            for (int i = 0; i < totalChunks; i++) {
                final int index = i + 1;
                final String chunkContent = chunks.get(i);

                CompletableFuture<String> future = CompletableFuture.supplyAsync(() -> {
                    if (requestId != null) {
                        MDC.put("requestId", requestId);
                    }
                    try {
                        checkCancelled(isCancelled);
                        semaphore.acquire();
                        try {
                            checkCancelled(isCancelled);
                            String mapPrompt = render(mapPromptTemplate, Map.of(
                                    "chunkIndex", String.valueOf(index),
                                    "totalChunks", String.valueOf(totalChunks),
                                    "disciplineName", safeDiscipline,
                                    "lessonTitle", safeLesson,
                                    "chunkContent", chunkContent
                            ));
                            CompletionResult chunkRes = activeClient().complete(
                                    mapPrompt,
                                    defaultOptions(450)
                            );
                            totalPromptTokens.addAndGet(chunkRes.promptTokens());
                            totalReplyTokens.addAndGet(chunkRes.replyTokens());

                            int done = completedChunks.incrementAndGet();
                            int pct = 15 + (int) Math.round((done / (double) totalChunks) * 55.0);
                            progress.onProgress(pct, "Analisando blocos em paralelo (" + done + "/" + totalChunks + ")...");
                            return "### Bloco " + index + " de " + totalChunks + "\n" + chunkRes.text().trim();
                        } finally {
                            semaphore.release();
                        }
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                        throw new CancellationException("Processamento interrompido.");
                    } finally {
                        MDC.remove("requestId");
                    }
                }, virtualExecutor);

                futures.add(future);
            }

            for (CompletableFuture<String> f : futures) {
                partialSummaries.add(joinUnwrapped(f));
            }
        }

        checkCancelled(isCancelled);
        progress.onProgress(78, "Consolidando síntese final, tags e grafo de conceitos (Reduce)...");

        String reducePrompt = render(reducePromptTemplate, Map.of(
                "disciplineName", safeDiscipline,
                "lessonTitle", safeLesson,
                "depth", safeDepth,
                "partialSummaries", String.join("\n\n", partialSummaries)
        ));

        CompletionResult reduceRes = activeClient().complete(
                reducePrompt,
                defaultOptions(properties.ai().maxTokens())
        );
        totalPromptTokens.addAndGet(reduceRes.promptTokens());
        totalReplyTokens.addAndGet(reduceRes.replyTokens());

        ParsedAiOutput parsed = parser.parse(reduceRes.text(), "Resumo: " + safeLesson);
        long totalLatency = System.currentTimeMillis() - startedAt;

        log.info("Map-Reduce concluido: chunks={}, latency={}ms, promptTokens={}, replyTokens={}",
                totalChunks, totalLatency, totalPromptTokens.get(), totalReplyTokens.get());

        return new OrchestrationResult(
                "MAP_REDUCE_PARALLEL",
                parsed,
                totalPromptTokens.get(),
                totalReplyTokens.get(),
                totalLatency,
                reduceRes.model()
        );
    }

    public OrchestrationResult generateByTopic(
            String topic,
            String disciplineName,
            String lessonTitle,
            String depth,
            ProgressCallback progress,
            BooleanSupplier isCancelled
    ) {
        long startedAt = System.currentTimeMillis();
        String safeDiscipline = nonBlankOr(disciplineName, "Estudos Gerais");
        String safeLesson = nonBlankOr(lessonTitle, topic);
        String safeDepth = normalizeDepth(depth);

        progress.onProgress(25, "Gerando resumo didático sobre \"" + topic + "\" via Senior Content Generator...");
        String prompt = render(topicPromptTemplate, Map.of(
                "disciplineName", safeDiscipline,
                "lessonTitle", safeLesson,
                "topic", topic,
                "depth", safeDepth
        ));

        CompletionResult res = activeClient().complete(prompt, defaultOptions(properties.ai().maxTokens()));
        checkCancelled(isCancelled);

        progress.onProgress(85, "Extraindo tags e mapa de conceitos...");
        ParsedAiOutput parsed = parser.parse(res.text(), "Resumo: " + topic);
        long totalLatency = System.currentTimeMillis() - startedAt;

        return new OrchestrationResult(
                "TOPIC_DIRECT",
                parsed,
                res.promptTokens(),
                res.replyTokens(),
                totalLatency,
                res.model()
        );
    }

    private ContentGeneratorPort activeClient() {
        if ("mock".equalsIgnoreCase(properties.ai().mode())) {
            return mockClient;
        }
        return seniorClient;
    }

    private CompletionOptions defaultOptions(int maxTokens) {
        return new CompletionOptions(
                properties.ai().model(),
                properties.ai().temperature(),
                maxTokens
        );
    }

    private void checkCancelled(BooleanSupplier isCancelled) {
        if (isCancelled != null && isCancelled.getAsBoolean()) {
            throw new CancellationException("Job cancelado pelo usuario.");
        }
    }

    private String joinUnwrapped(CompletableFuture<String> future) {
        try {
            return future.join();
        } catch (CompletionException ce) {
            if (ce.getCause() instanceof RuntimeException re) {
                throw re;
            }
            throw ApiException.aiUnavailable("Erro durante processamento paralelo de blocos.", ce.getCause());
        }
    }

    private String loadPrompt(String path) {
        try {
            return new ClassPathResource(path).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Nao foi possivel carregar template de prompt: " + path, e);
        }
    }

    private String render(String template, Map<String, String> vars) {
        String rendered = template;
        for (Map.Entry<String, String> entry : vars.entrySet()) {
            rendered = rendered.replace("{{" + entry.getKey() + "}}", entry.getValue() == null ? "" : entry.getValue());
        }
        return rendered;
    }

    private String nonBlankOr(String value, String fallback) {
        return (value == null || value.isBlank()) ? fallback : value.trim();
    }

    private String normalizeDepth(String depth) {
        if (depth == null || depth.isBlank()) {
            return "COMPLETO (equilibrado entre clareza e profundidade)";
        }
        return switch (depth.trim().toUpperCase()) {
            case "OBJETIVO" -> "OBJETIVO (conciso, direto ao ponto para leitura em 2 minutos)";
            case "REVISAO" -> "REVISAO PARA PROVA (foco em formulas, pegadinhas comuns e checklist de perguntas)";
            default -> "COMPLETO (didatico, estruturado com exemplos e conexoes)";
        };
    }

    @FunctionalInterface
    public interface ProgressCallback {
        void onProgress(int percentage, String stageLabel);
    }

    public record OrchestrationResult(
            String strategy,
            ParsedAiOutput output,
            int promptTokens,
            int replyTokens,
            long latencyMs,
            String model
    ) {}
}
