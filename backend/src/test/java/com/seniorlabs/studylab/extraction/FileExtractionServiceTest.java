package com.seniorlabs.studylab.extraction;

import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.config.AppProperties;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FileExtractionServiceTest {

    private FileExtractionService service;

    @BeforeEach
    void setUp() {
        var props = new AppProperties(
                "http://localhost:4200",
                false,
                new AppProperties.SeniorProperties("http://auth", "http://comp", "k", "s", "t"),
                new AppProperties.AiProperties("mock", "AZURE_OPEN_AI", "gpt-4o-mini", 0.4, 2000, 30, 4, 12000, 11000, 6, 20, 15)
        );
        this.service = new FileExtractionService(props);
    }

    @Test
    void shouldExtractTextFromTxtPreservingUtf8AndMetrics() {
        String content = "Aula 03 — Funções Quadráticas.\n\nA parábola representa o comportamento da função f(x) = ax^2 + bx + c.";
        var result = service.extractFromBytes("aula03.txt", content.getBytes(StandardCharsets.UTF_8));

        assertThat(result.filename()).isEqualTo("aula03.txt");
        assertThat(result.text()).contains("Funções Quadráticas").contains("parábola");
        assertThat(result.wordCount()).isGreaterThan(10);
        assertThat(result.recommendedStrategy()).isEqualTo("SINGLE_SHOT");
    }

    @Test
    void shouldExtractTextFromRealDocxDocument() throws Exception {
        byte[] docxBytes;
        try (XWPFDocument doc = new XWPFDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            doc.createParagraph().createRun().setText("Engenharia de Software Moderna com Spring Boot e PostgreSQL.");
            doc.createParagraph().createRun().setText("Busca Full-Text nativa em português com índices GIN.");
            doc.write(out);
            docxBytes = out.toByteArray();
        }

        var result = service.extractFromBytes("arquitetura.docx", docxBytes);

        assertThat(result.text()).contains("Engenharia de Software Moderna").contains("índices GIN");
        assertThat(result.wordCount()).isGreaterThan(12);
    }

    @Test
    void shouldExtractTextFromRealPdfDocument() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(PDType1Font.HELVETICA, 12);
                cs.newLineAtOffset(50, 700);
                cs.showText("Aula 01: Introducao a Grafos de Conhecimento e LLMs.");
                cs.endText();
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        var result = service.extractFromBytes("grafos.pdf", pdfBytes);

        assertThat(result.detectedMimeType()).contains("pdf");
        assertThat(result.text()).contains("Grafos de Conhecimento");
    }

    @Test
    void shouldRecommendMapReduceForLongDocument() {
        String longText = "Estudo aprofundado sobre algoritmos distribuidos, paralelismo e arquitetura limpa. ".repeat(800);
        var result = service.extractFromBytes("apostila-100p.txt", longText.getBytes(StandardCharsets.UTF_8));

        assertThat(result.recommendedStrategy()).isEqualTo("MAP_REDUCE_PARALLEL");
        assertThat(result.estimatedTokens()).isGreaterThan(12000);
    }

    @Test
    void shouldRejectUnsupportedExtension() {
        assertThatThrownBy(() -> service.extractFromBytes("malware.exe", "MZ...".getBytes()))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void shouldCleanPdfHyphenationAndExcessWhitespace() {
        String dirty = "A educa-\ncao moderna   usa    inteligen-\ncia artificial.\n\n\n\nProximo paragrafo.";
        String cleaned = FileExtractionService.sanitizeExtractedText(dirty);

        assertThat(cleaned).isEqualTo("A educacao moderna usa inteligencia artificial.\n\nProximo paragrafo.");
    }

    @Test
    void shouldUseRealPdfPageCountFromMetadataAndCleanFootersAndWrappedLines() throws Exception {
        byte[] pdfBytes;
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int p = 1; p <= 3; p++) {
                PDPage page = new PDPage();
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(PDType1Font.HELVETICA, 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText("Conteudo da pagina " + p + " sobre algoritmos e logica.");
                    cs.endText();
                }
            }
            doc.save(out);
            pdfBytes = out.toByteArray();
        }

        var result = service.extractFromBytes("apostila-3p.pdf", pdfBytes);
        assertThat(result.estimatedPages()).isEqualTo(3);

        String dirtyPdf = """
                A logica de programacao e a disciplina fundamental que estrutura o raciocinio humano de

                forma rigorosa e sequencial para maquinas deterministas.

                Manual Completo de Logica de Programacao Pagina 1 de 24

                inicio

                escreva("Ola")

                fimalgoritmo
                """;
        String cleaned = FileExtractionService.sanitizeExtractedText(dirtyPdf, true);

        assertThat(cleaned).contains("raciocinio humano de forma rigorosa e sequencial");
        assertThat(cleaned).doesNotContain("Pagina 1 de 24");
        assertThat(cleaned).contains("inicio\n\nescreva(\"Ola\")");
    }

    @Test
    void shouldDecodeAnsiWindows1252TxtWithoutMojibake() {
        String original = "Aula 02 — Lógica de Programação: Funções, Variáveis e Acentuação.";
        byte[] ansiBytes = original.getBytes(java.nio.charset.Charset.forName("windows-1252"));

        var result = service.extractFromBytes("notas-ansi.txt", ansiBytes);

        assertThat(result.text()).isEqualTo(original);
        assertThat(result.wordCount()).isGreaterThan(8);
    }
}
