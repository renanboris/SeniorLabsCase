package com.seniorlabs.studylab.common;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Funcoes puras utilitarias para metricas de texto, estimativa de tokens e normalizacao pt-BR.
 */
public final class TextMetrics {

    private TextMetrics() {}

    public static int countWords(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return text.trim().split("\\s+").length;
    }

    public static int countChars(String text) {
        return text == null ? 0 : text.length();
    }

    public static int estimateReadingMinutes(int wordCount) {
        return Math.max(1, (int) Math.ceil(wordCount / 200.0));
    }

    /**
     * Estimativa calibrada para portugues + conteudo tecnico/codigo (~3.0 caracteres por token em o200k_base).
     */
    public static int estimateTokens(String text) {
        if (text == null || text.isBlank()) {
            return 0;
        }
        return Math.max(1, (int) Math.ceil(text.length() / 3.0));
    }

    public static int estimatePages(int wordCount) {
        return Math.max(1, (int) Math.ceil(wordCount / 380.0));
    }

    public static String normalizeTag(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim()
                .replaceFirst("^#+", "")
                .replaceAll("\\s+", "-")
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Chave sem acentos para deduplicar tags semanticamente identicas (ex.: "logica" vs "lógica").
     */
    public static String normalizeTagKey(String raw) {
        String normalized = normalizeTag(raw);
        if (normalized.isBlank()) {
            return "";
        }
        String decomposed = Normalizer.normalize(normalized, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "");
    }

    public static String normalizeKey(String raw) {
        if (raw == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }
}
