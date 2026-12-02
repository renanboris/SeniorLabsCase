package com.seniorlabs.studylab.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Arrays;
import java.util.List;

/**
 * Configuracoes fortemente tipadas da aplicacao (equivalente a BaseSettings do Pydantic).
 * Todas as credenciais sensiveis sao injetadas via variaveis de ambiente no backend.
 */
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        String corsAllowedOrigins,
        boolean seedDemoData,
        SeniorProperties senior,
        AiProperties ai
) {
    public List<String> allowedOriginsList() {
        if (corsAllowedOrigins == null || corsAllowedOrigins.isBlank()) {
            return List.of("http://localhost:4200");
        }
        return Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .toList();
    }

    public record SeniorProperties(
            String authUrl,
            String completionsUrl,
            String accessKey,
            String secret,
            String tenantName
    ) {
        public boolean hasCredentials() {
            return accessKey != null && !accessKey.isBlank()
                    && secret != null && !secret.isBlank();
        }
    }

    public record AiProperties(
            String mode,
            String provider,
            String model,
            double temperature,
            int maxTokens,
            int timeoutSeconds,
            int maxConcurrency,
            int singleShotTokenThreshold,
            int chunkTargetTokens,
            int maxChunks,
            int rateLimitCapacity,
            int rateLimitRefillMinutes
    ) {}
}
