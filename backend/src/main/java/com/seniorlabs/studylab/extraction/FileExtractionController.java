package com.seniorlabs.studylab.extraction;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/files")
@Tag(name = "Extracao de Arquivos", description = "Upload e extracao de texto bruto de PDF, DOCX e TXT no backend")
public class FileExtractionController {

    private final FileExtractionService extractionService;

    public FileExtractionController(FileExtractionService extractionService) {
        this.extractionService = extractionService;
    }

    @PostMapping(value = "/extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Extrair texto de PDF, DOCX ou TXT",
            description = "Recebe o arquivo enviado pelo usuario, valida o tipo real, extrai o texto no backend e retorna pre-visualizacao e metricas."
    )
    public ExtractedTextResponse extractText(@RequestParam("file") MultipartFile file) {
        return extractionService.extract(file);
    }
}
