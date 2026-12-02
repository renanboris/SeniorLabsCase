package com.seniorlabs.studylab.study.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class SummaryDtos {

    private SummaryDtos() {}

    public record ConceptRelationInput(
            String source,
            String target,
            String label
    ) {}

    public record SummaryUpsertRequest(
            @NotNull(message = "A aula vinculada ao resumo é obrigatória.")
            UUID lessonId,

            @NotBlank(message = "O título do resumo é obrigatório.")
            @Size(max = 200, message = "O título deve ter no máximo 200 caracteres.")
            String title,

            @NotBlank(message = "O conteúdo do resumo é obrigatório.")
            @Size(max = 200_000, message = "O conteúdo do resumo deve ter no máximo 200.000 caracteres.")
            String content,

            List<String> tags,
            String sourceType,
            @Size(max = 255, message = "O nome do arquivo deve ter no máximo 255 caracteres.")
            String sourceFilename,
            Integer promptTokens,
            Integer replyTokens,
            @Size(max = 80, message = "O nome do modelo deve ter no máximo 80 caracteres.")
            String aiModel,
            boolean overwriteExisting,
            List<String> concepts,
            List<ConceptRelationInput> relations
    ) {}

    public record SummaryUpdateRequest(
            @NotBlank(message = "O título do resumo é obrigatório.")
            @Size(max = 200, message = "O título deve ter no máximo 200 caracteres.")
            String title,

            @NotBlank(message = "O conteúdo do resumo é obrigatório.")
            @Size(max = 200_000, message = "O conteúdo do resumo deve ter no máximo 200.000 caracteres.")
            String content,

            List<String> tags,
            String sourceType,
            @Size(max = 255, message = "O nome do arquivo deve ter no máximo 255 caracteres.")
            String sourceFilename,
            Integer promptTokens,
            Integer replyTokens,
            @Size(max = 80, message = "O nome do modelo deve ter no máximo 80 caracteres.")
            String aiModel,
            List<String> concepts,
            List<ConceptRelationInput> relations
    ) {}

    public record SummaryResponse(
            UUID id,
            UUID lessonId,
            String lessonTitle,
            UUID disciplineId,
            String disciplineName,
            String disciplineColorHex,
            String title,
            String content,
            String snippet,
            List<String> tags,
            String sourceType,
            String sourceFilename,
            int wordCount,
            int charCount,
            int readingMinutes,
            Integer promptTokens,
            Integer replyTokens,
            String aiModel,
            Double relevanceScore,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record TagStatResponse(
            UUID id,
            String name,
            int summaryCount
    ) {}
}
