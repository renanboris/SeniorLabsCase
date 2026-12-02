package com.seniorlabs.studylab.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class AiDtos {

    private AiDtos() {}

    public record SummarizeTextRequest(
            UUID lessonId,
            @Size(max = 120) String disciplineName,
            @Size(max = 180) String lessonTitle,
            @Size(max = 255) String sourceFilename,

            @NotBlank(message = "Informe o texto extraído para gerar o resumo.")
            @Size(min = 30, max = 600_000, message = "O texto deve ter entre 30 e 600.000 caracteres para ser resumido.")
            String text,

            String depth // OBJETIVO | COMPLETO | REVISAO
    ) {}

    public record GenerateByTopicRequest(
            UUID lessonId,
            @Size(max = 120) String disciplineName,
            @Size(max = 180) String lessonTitle,

            @NotBlank(message = "Informe o tópico ou tema para geração do resumo.")
            @Size(min = 3, max = 300, message = "O tópico deve ter entre 3 e 300 caracteres.")
            String topic,

            String depth // OBJETIVO | COMPLETO | REVISAO
    ) {}

    public record ConceptRelationDto(
            String source,
            String target,
            String label
    ) {}

    public record AiJobResponse(
            UUID id,
            UUID lessonId,
            String mode,
            String status,
            int progressPct,
            String stageLabel,
            String strategy,
            String suggestedTitle,
            String resultMarkdown,
            List<String> suggestedTags,
            List<String> extractedConcepts,
            List<ConceptRelationDto> extractedRelations,
            int promptTokens,
            int replyTokens,
            long latencyMs,
            String aiModel,
            String errorMessage,
            Instant createdAt,
            Instant completedAt
    ) {}

    public record AiStatusResponse(
            String mode,
            String provider,
            String model,
            boolean seniorCredentialsConfigured,
            int rateLimitCapacity,
            int rateLimitRefillMinutes
    ) {}
}
