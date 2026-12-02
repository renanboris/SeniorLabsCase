package com.seniorlabs.studylab.study.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class DisciplineDtos {

    private DisciplineDtos() {}

    public record DisciplineRequest(
            @NotBlank(message = "O nome da disciplina é obrigatório.")
            @Size(max = 120, message = "O nome da disciplina deve ter no máximo 120 caracteres.")
            String name,

            @Size(max = 1000, message = "A descrição deve ter no máximo 1000 caracteres.")
            String description,

            @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "A cor deve estar no formato hexadecimal, ex: #0D9488.")
            String colorHex
    ) {}

    public record DisciplineResponse(
            UUID id,
            String name,
            String description,
            String colorHex,
            int lessonCount,
            int summaryCount,
            Instant createdAt,
            Instant updatedAt
    ) {}
}
