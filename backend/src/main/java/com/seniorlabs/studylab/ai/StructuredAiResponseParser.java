package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.ai.dto.AiDtos.ConceptRelationDto;
import com.seniorlabs.studylab.common.TextMetrics;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Parser resiliente (inspirado em System-1 Structured Output):
 * Extrai JSON tipado da resposta da LLM mesmo quando envolto em blocos markdown,
 * com fallback seguro para texto puro caso a LLM desvie do formato JSON.
 */
@Component
public class StructuredAiResponseParser {

    private static final Logger log = LoggerFactory.getLogger(StructuredAiResponseParser.class);

    private final ObjectMapper objectMapper;

    public StructuredAiResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public ParsedAiOutput parse(String rawText, String fallbackTitle) {
        if (rawText == null || rawText.isBlank()) {
            return new ParsedAiOutput(fallbackTitle, "", List.of(), List.of(), List.of());
        }

        String candidate = extractJsonObject(rawText);
        if (candidate != null) {
            try {
                JsonNode root = objectMapper.readTree(candidate);
                String title = root.path("title").asText("").trim();
                String markdown = root.path("summaryMarkdown").asText("").trim();
                if (markdown.isBlank()) {
                    markdown = root.path("summary").asText("").trim();
                }

                List<String> tags = readStringList(root.path("tags"), true);
                List<String> concepts = readStringList(root.path("concepts"), false);
                List<ConceptRelationDto> relations = readRelations(root.path("relations"));

                if (!markdown.isBlank()) {
                    return new ParsedAiOutput(
                            title.isBlank() ? fallbackTitle : truncate(title, 195),
                            markdown,
                            tags,
                            concepts,
                            relations
                    );
                }
            } catch (Exception e) {
                log.warn("Resposta da IA nao veio em JSON estrito ({}). Aplicando fallback seguro de Markdown.", e.getMessage());
            }
        }

        // Recuperacao resiliente para JSON truncado por max_tokens (nunca exibe JSON bruto ao usuario)
        ParsedAiOutput recovered = tryRecoverTruncatedJson(rawText, fallbackTitle);
        if (recovered != null) {
            log.warn("JSON parcialmente truncado recuperado com sucesso pelo parser resiliente.");
            return recovered;
        }

        // Fallback gracioso: utiliza o texto retornado diretamente como Markdown valido
        String cleanFallback = rawText.trim()
                .replaceAll("^```(?:markdown|md|json)?\\s*", "")
                .replaceAll("\\s*```$", "")
                .trim();

        return new ParsedAiOutput(
                fallbackTitle,
                cleanFallback,
                List.of("resumo-ia"),
                List.of(),
                List.of()
        );
    }

    private ParsedAiOutput tryRecoverTruncatedJson(String raw, String fallbackTitle) {
        if (!raw.contains("\"summaryMarkdown\"") && !raw.contains("\"summary\"")) {
            return null;
        }
        String extractedTitle = extractJsonStringField(raw, "title");
        String extractedMd = extractJsonStringField(raw, "summaryMarkdown");
        if (extractedMd == null || extractedMd.isBlank()) {
            extractedMd = extractJsonStringField(raw, "summary");
        }
        if (extractedMd == null || extractedMd.isBlank()) {
            return null;
        }
        List<String> tags = extractJsonArrayStrings(raw, "tags", true);
        List<String> concepts = extractJsonArrayStrings(raw, "concepts", false);
        List<ConceptRelationDto> relations = extractJsonRelations(raw);
        return new ParsedAiOutput(
                (extractedTitle == null || extractedTitle.isBlank()) ? fallbackTitle : truncate(extractedTitle, 195),
                extractedMd.trim(),
                tags.isEmpty() ? List.of("resumo-ia") : tags,
                concepts,
                relations
        );
    }

    private List<ConceptRelationDto> extractJsonRelations(String raw) {
        String key = "\"relations\"";
        int keyIdx = raw.indexOf(key);
        if (keyIdx < 0) return List.of();
        int openBracket = raw.indexOf('[', keyIdx + key.length());
        int closeBracket = openBracket >= 0 ? raw.indexOf(']', openBracket + 1) : -1;
        if (openBracket < 0 || closeBracket < 0) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(raw.substring(openBracket, closeBracket + 1));
            return readRelations(arr);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String extractJsonStringField(String raw, String fieldName) {
        String key = "\"" + fieldName + "\"";
        int keyIdx = raw.indexOf(key);
        if (keyIdx < 0) return null;
        int colonIdx = raw.indexOf(':', keyIdx + key.length());
        if (colonIdx < 0) return null;
        int startQuote = raw.indexOf('"', colonIdx + 1);
        if (startQuote < 0) return null;

        StringBuilder sb = new StringBuilder();
        boolean escaped = false;
        for (int i = startQuote + 1; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (escaped) {
                switch (c) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case '"' -> sb.append('"');
                    case '\\' -> sb.append('\\');
                    default -> sb.append(c);
                }
                escaped = false;
            } else if (c == '\\') {
                escaped = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private List<String> extractJsonArrayStrings(String raw, String fieldName, boolean asTag) {
        String key = "\"" + fieldName + "\"";
        int keyIdx = raw.indexOf(key);
        if (keyIdx < 0) return List.of();
        int openBracket = raw.indexOf('[', keyIdx + key.length());
        int closeBracket = openBracket >= 0 ? raw.indexOf(']', openBracket + 1) : -1;
        if (openBracket < 0 || closeBracket < 0) return List.of();
        try {
            JsonNode arr = objectMapper.readTree(raw.substring(openBracket, closeBracket + 1));
            return readStringList(arr, asTag);
        } catch (Exception ignored) {
            return List.of();
        }
    }

    private String extractJsonObject(String raw) {
        String trimmed = raw.trim();
        // Remove cercas markdown ```json ... ```
        if (trimmed.startsWith("```")) {
            int firstNewline = trimmed.indexOf('\n');
            if (firstNewline > 0) {
                trimmed = trimmed.substring(firstNewline + 1);
            }
            if (trimmed.endsWith("```")) {
                trimmed = trimmed.substring(0, trimmed.length() - 3);
            }
            trimmed = trimmed.trim();
        }
        int start = trimmed.indexOf('{');
        int end = trimmed.lastIndexOf('}');
        if (start >= 0 && end > start) {
            return trimmed.substring(start, end + 1);
        }
        return null;
    }

    private List<String> readStringList(JsonNode arrayNode, boolean asTag) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        if (asTag) {
            Map<String, String> byKey = new LinkedHashMap<>();
            for (JsonNode item : arrayNode) {
                if (item.isTextual()) {
                    String value = TextMetrics.normalizeTag(item.asText());
                    if (!value.isBlank() && value.length() <= 80) {
                        String key = TextMetrics.normalizeTagKey(value);
                        byKey.merge(key, value, (existing, candidate) ->
                                !existing.equals(key) ? existing : candidate);
                    }
                }
            }
            return new ArrayList<>(byKey.values());
        }
        Set<String> result = new LinkedHashSet<>();
        for (JsonNode item : arrayNode) {
            if (item.isTextual()) {
                String value = item.asText().trim();
                if (!value.isBlank() && value.length() <= 80) {
                    result.add(value);
                }
            }
        }
        return new ArrayList<>(result);
    }

    private List<ConceptRelationDto> readRelations(JsonNode arrayNode) {
        if (arrayNode == null || !arrayNode.isArray()) {
            return List.of();
        }
        List<ConceptRelationDto> relations = new ArrayList<>();
        for (JsonNode item : arrayNode) {
            String src = item.path("source").asText("").trim();
            String tgt = item.path("target").asText("").trim();
            String lbl = item.path("label").asText("relaciona-se com").trim();
            if (!src.isBlank() && !tgt.isBlank() && !src.equalsIgnoreCase(tgt)) {
                relations.add(new ConceptRelationDto(truncate(src, 100), truncate(tgt, 100), truncate(lbl, 70)));
            }
        }
        return relations;
    }

    private String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    public record ParsedAiOutput(
            String title,
            String summaryMarkdown,
            List<String> tags,
            List<String> concepts,
            List<ConceptRelationDto> relations
    ) {}
}
