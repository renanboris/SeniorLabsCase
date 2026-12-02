package com.seniorlabs.studylab.ai;

/**
 * Porta (Ports & Adapters) para o provedor de IA generativa.
 * Permite trocar ou testar o motor de IA (Senior Content Generator vs Mock) sem acoplar o dominio.
 */
public interface ContentGeneratorPort {

    CompletionResult complete(String prompt, CompletionOptions options);

    record CompletionOptions(
            String model,
            double temperature,
            int maxTokens
    ) {}

    record CompletionResult(
            String text,
            int promptTokens,
            int replyTokens,
            String model,
            long latencyMs
    ) {}
}
