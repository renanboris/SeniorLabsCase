package com.seniorlabs.studylab.study.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class LessonDtos {

    private LessonDtos() {}

    public record LessonRequest(
            @NotNull(message = "A disciplina da aula é obrigatória.")
            UUID disciplineId,

            @NotBlank(message = "O título da aula é obrigatório.")
            @Size(max = 180, message = "O título da aula deve ter no máximo 180 caracteres.")
            String title,

            @Min(value = 1, message = "A ordem da aula deve ser maior ou igual a 1.")
            Integer lessonOrder,

            LocalDate lessonDate
    ) {}

    public record LessonResponse(
            UUID id,
            UUID disciplineId,
            String disciplineName,
            String disciplineColorHex,
            String title,
            int lessonOrder,
            LocalDate lessonDate,
            boolean hasSummary,
            UUID summaryId,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
