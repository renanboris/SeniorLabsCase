package com.seniorlabs.studylab.extraction;

import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.config.AppProperties;
import org.apache.tika.Tika;
import org.apache.tika.exception.TikaException;
import org.apache.tika.metadata.Metadata;
import org.apache.tika.metadata.TikaCoreProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

/**
 * Extracao unificada de texto no backend utilizando Apache Tika.
 * Valida extensao e MIME real (magic bytes) para PDF, DOCX e TXT, higienizando ruido tipografico.
 */
@Service
public class FileExtractionService {

    private static final Logger log = LoggerFactory.getLogger(FileExtractionService.class);

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "txt", "md");
    private static final Set<String> ALLOWED_MIME_PREFIXES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/x-tika-ooxml",
            "text/plain",
            "text/markdown"
    );

    private final Tika tika;
    private final AppProperties properties;

    public FileExtractionService(AppProperties properties) {
        this.tika = new Tika();
        // Permite ate 2 milhoes de caracteres (~150+ paginas) sem truncar silenciosamente
        this.tika.setMaxStringLength(2_000_000);
        this.properties = properties;
    }

    public ExtractedTextResponse extract(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("Selecione um arquivo não vazio nos formatos PDF, DOCX ou TXT.");
        }

        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "documento.txt";
        String ext = extractExtension(filename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest(
                    "Formato de arquivo não suportado (." + ext + "). Envie um arquivo PDF, DOCX ou TXT."
            );
        }

        try {
            byte[] bytes = file.getBytes();
            return extractFromBytes(filename, bytes);
        } catch (IOException e) {
            throw ApiException.badRequest("Não foi possível ler o arquivo enviado.");
        }
    }

    public ExtractedTextResponse extractFromBytes(String filename, byte[] bytes) {
        if (bytes == null || bytes.length == 0) {
            throw ApiException.badRequest("O arquivo enviado está vazio.");
        }

        String ext = extractExtension(filename);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Formato não suportado. Utilize PDF, DOCX ou TXT.");
        }

        try {
            String detectedMime = tika.detect(bytes, filename);
            if (!isAllowedMime(detectedMime, ext)) {
                throw ApiException.badRequest(
                        "O conteúdo real do arquivo (" + detectedMime + ") não corresponde a um PDF, DOCX ou TXT válido."
                );
            }

            String rawText;
            Integer metadataPages = null;
            if ("txt".equals(ext) || "md".equals(ext)) {
                rawText = decodeTextWithCharsetFallback(bytes);
            } else {
                Metadata metadata = new Metadata();
                metadata.set(TikaCoreProperties.RESOURCE_NAME_KEY, filename);
                rawText = tika.parseToString(new ByteArrayInputStream(bytes), metadata);
                metadataPages = extractPageCountFromMetadata(metadata);
            }

            String cleaned = sanitizeExtractedText(rawText, "pdf".equals(ext));
            if (cleaned.isBlank()) {
                throw ApiException.badRequest(
                        "Não foi possível extrair texto legível do arquivo. Verifique se o PDF não é apenas imagem escaneada."
                );
            }

            int charCount = TextMetrics.countChars(cleaned);
            int wordCount = TextMetrics.countWords(cleaned);
            int estimatedPages = (metadataPages != null && metadataPages > 0)
                    ? metadataPages
                    : TextMetrics.estimatePages(wordCount);
            int estimatedTokens = TextMetrics.estimateTokens(cleaned);
            String strategy = estimatedTokens <= properties.ai().singleShotTokenThreshold()
                    ? "SINGLE_SHOT"
                    : "MAP_REDUCE_PARALLEL";

            log.info("Extracao concluida: file='{}', mime='{}', words={}, pages={} (source={}), tokens~={}, strategy={}",
                    filename, detectedMime, wordCount, estimatedPages,
                    metadataPages != null ? "metadata" : "estimated", estimatedTokens, strategy);

            return new ExtractedTextResponse(
                    filename,
                    detectedMime,
                    cleaned,
                    charCount,
                    wordCount,
                    estimatedPages,
                    estimatedTokens,
                    strategy
            );
        } catch (ApiException e) {
            throw e;
        } catch (IOException | TikaException e) {
            log.warn("Falha ao extrair texto de '{}': {}", filename, e.getMessage());
            throw ApiException.badRequest(
                    "Não foi possível processar o arquivo '" + filename + "'. Verifique se o arquivo não está corrompido ou protegido por senha."
            );
        }
    }

    /**
     * Decodifica arquivos TXT/MD priorizando UTF-8 estrito, com fallback automatico para
     * Windows-1252 (ANSI) para suportar arquivos gerados no Bloco de Notas legado sem mojibake.
     */
    static String decodeTextWithCharsetFallback(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException e) {
            return new String(bytes, Charset.forName("windows-1252"));
        }
    }

    /**
     * Remove ruido comum de extracao de PDF/DOCX sem perder paragrafos ou estrutura semantica.
     */
    static String sanitizeExtractedText(String raw) {
        return sanitizeExtractedText(raw, false);
    }

    static String sanitizeExtractedText(String raw, boolean isPdf) {
        if (raw == null) {
            return "";
        }
        String text = raw
                .replace("\uFEFF", "")
                .replace("\u0000", "")
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                // Remove hifenizacao de quebra de linha de PDFs ("educa-\ncao" -> "educacao")
                .replaceAll("(?<=\\p{L})-\\n+(?=\\p{L})", "")
                // Colapsa espacos horizontais excessivos preservando quebras de linha
                .replaceAll("[ \\t\\x0B\\f]+", " ");

        if (isPdf) {
            // Remove rodapes/cabecalhos repetitivos de paginacao ("... Pagina 3 de 24" / "Page 3 of 24")
            text = text
                    .replaceAll("(?im)^[ \\t]*[^\\n]{0,120}\\bP[áa]gina\\s+\\d+\\s+de\\s+\\d+[ \\t]*$", "")
                    .replaceAll("(?im)^[ \\t]*[^\\n]{0,120}\\bPage\\s+\\d+\\s+of\\s+\\d+[ \\t]*$", "");
            text = collapseWrappedPdfLines(text);
        }

        // Remove espacos residuais no inicio/fim de linha e limita linhas em branco a no maximo 2
        return text
                .replaceAll("(?m)^[ ]+|[ ]+$", "")
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    /**
     * Une quebras de linha artificiais geradas pelo PDFParser no meio da mesma frase,
     * preservando blocos de codigo (linhas curtas), titulos, listas e paragrafos reais.
     */
    private static String collapseWrappedPdfLines(String text) {
        String[] lines = text.split("\n", -1);
        StringBuilder out = new StringBuilder(text.length());

        int i = 0;
        while (i < lines.length) {
            String current = lines[i].trim();
            if (current.isEmpty()) {
                out.append('\n');
                i++;
                continue;
            }

            // Avanca por uma eventual unica linha vazia para verificar se a proxima continua a mesma frase
            int nextIdx = i + 1;
            int blankLinesBetween = 0;
            while (nextIdx < lines.length && lines[nextIdx].trim().isEmpty()) {
                blankLinesBetween++;
                nextIdx++;
            }

            out.append(current);

            if (nextIdx < lines.length
                    && blankLinesBetween <= 1
                    && shouldJoinWrappedLine(current, lines[nextIdx].trim())) {
                out.append(' ');
                i = nextIdx;
            } else {
                out.append('\n');
                i++;
            }
        }
        return out.toString();
    }

    private static boolean shouldJoinWrappedLine(String currentLine, String nextLine) {
        if (currentLine.length() < 48 || nextLine.isEmpty()) {
            return false;
        }
        char last = currentLine.charAt(currentLine.length() - 1);
        char firstNext = nextLine.charAt(0);
        boolean endsMidSentence = Character.isLowerCase(last) || last == ',' || last == '—' || last == '(';
        boolean startsContinuation = Character.isLowerCase(firstNext);
        return endsMidSentence && startsContinuation;
    }

    private Integer extractPageCountFromMetadata(Metadata metadata) {
        String[] keys = {"xmpTPg:NPages", "meta:page-count", "Page-Count"};
        for (String key : keys) {
            String val = metadata.get(key);
            if (val != null && !val.isBlank()) {
                try {
                    int parsed = Integer.parseInt(val.trim());
                    if (parsed > 0) {
                        return parsed;
                    }
                } catch (NumberFormatException ignored) {
                    // tenta proxima chave de metadado
                }
            }
        }
        return null;
    }

    private String extractExtension(String filename) {
        int idx = filename.lastIndexOf('.');
        if (idx < 0 || idx == filename.length() - 1) {
            return "";
        }
        return filename.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    private boolean isAllowedMime(String detectedMime, String ext) {
        if (detectedMime == null) {
            return false;
        }
        String normalized = detectedMime.toLowerCase(Locale.ROOT);
        if (ALLOWED_MIME_PREFIXES.stream().anyMatch(normalized::startsWith)) {
            return true;
        }
        // Arquivos .docx as vezes sao detectados como application/zip quando compactados fora do Word
        return "docx".equals(ext) && normalized.equals("application/zip");
    }
}
