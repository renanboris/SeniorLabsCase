package com.seniorlabs.studylab.ai;

import com.seniorlabs.studylab.common.TextMetrics;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Chunking semantico consciente de paragrafos com controle de orcamento de blocos.
 * Garante cobertura de inicio, meio e fim mesmo para documentos de 100+ paginas sem estourar SLA.
 */
@Component
public class TextChunker {

    public List<String> chunk(String text, int targetTokensPerChunk, int maxChunks) {
        if (text == null || text.isBlank()) {
            return List.of();
        }

        int targetChars = Math.max(2000, (int) (targetTokensPerChunk * 3.0));
        if (text.length() <= targetChars) {
            return List.of(text.trim());
        }

        String[] paragraphs = text.split("\\n\\s*\\n");
        List<String> rawChunks = new ArrayList<>();
        StringBuilder current = new StringBuilder();

        for (String paragraph : paragraphs) {
            String p = paragraph.trim();
            if (p.isEmpty()) {
                continue;
            }
            if (p.length() > targetChars) {
                if (!current.isEmpty()) {
                    rawChunks.add(current.toString().trim());
                    current.setLength(0);
                }
                splitOversizedParagraph(p, targetChars, rawChunks);
                continue;
            }
            if (!current.isEmpty() && current.length() + p.length() + 2 > targetChars) {
                rawChunks.add(current.toString().trim());
                current.setLength(0);
            }
            if (!current.isEmpty()) {
                current.append("\n\n");
            }
            current.append(p);
        }
        if (!current.isEmpty()) {
            rawChunks.add(current.toString().trim());
        }

        if (rawChunks.size() <= maxChunks) {
            return rawChunks;
        }

        // Compactacao estrutural balanceada: distribui todos os blocos em `maxChunks` grupos
        // preservando inicio, meio e fim de cada faixa dentro do orcamento de tokens.
        return balanceIntoBudget(rawChunks, maxChunks, targetChars);
    }

    private void splitOversizedParagraph(String paragraph, int targetChars, List<String> output) {
        int start = 0;
        while (start < paragraph.length()) {
            int end = Math.min(paragraph.length(), start + targetChars);
            if (end < paragraph.length()) {
                int lastDot = paragraph.lastIndexOf('.', end);
                int lastSpace = paragraph.lastIndexOf(' ', end);
                int cut = lastDot > start + targetChars / 2 ? lastDot + 1
                        : (lastSpace > start + targetChars / 2 ? lastSpace : end);
                end = cut;
            }
            output.add(paragraph.substring(start, end).trim());
            start = end;
        }
    }

    private List<String> balanceIntoBudget(List<String> rawChunks, int maxChunks, int targetChars) {
        List<String> balanced = new ArrayList<>(maxChunks);
        double step = (double) rawChunks.size() / maxChunks;
        for (int i = 0; i < maxChunks; i++) {
            int from = (int) Math.floor(i * step);
            int to = Math.min(rawChunks.size(), (int) Math.floor((i + 1) * step));
            if (from >= to) {
                to = Math.min(rawChunks.size(), from + 1);
            }
            StringBuilder merged = new StringBuilder();
            int perPartBudget = Math.max(800, targetChars / Math.max(1, (to - from)));
            for (int j = from; j < to; j++) {
                String piece = rawChunks.get(j);
                if (piece.length() > perPartBudget) {
                    piece = piece.substring(0, perPartBudget).trim() + "...";
                }
                if (!merged.isEmpty()) {
                    merged.append("\n\n");
                }
                merged.append(piece);
            }
            balanced.add(merged.toString());
        }
        return balanced;
    }

    public int estimateTotalTokens(List<String> chunks) {
        return chunks.stream().mapToInt(TextMetrics::estimateTokens).sum();
    }
}
