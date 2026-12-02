package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.study.dto.SearchDtos.PagedResponse;
import com.seniorlabs.studylab.study.dto.SearchDtos.SummarySearchFilter;
import com.seniorlabs.studylab.study.dto.SummaryDtos.SummaryResponse;
import com.seniorlabs.studylab.study.dto.SummaryDtos.SummaryUpdateRequest;
import com.seniorlabs.studylab.study.dto.SummaryDtos.SummaryUpsertRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/summaries")
@Tag(name = "Resumos e Busca", description = "CRUD de resumos com tags e busca Full-Text em portugues")
public class SummaryController {

    private final StudyService studyService;

    public SummaryController(StudyService studyService) {
        this.studyService = studyService;
    }

    @GetMapping
    @Operation(
            summary = "Buscar e listar resumos",
            description = "Busca Full-Text em titulos, tags e conteudo; filtra por disciplina, aula e tags; ordena por date, relevance ou size."
    )
    public PagedResponse<SummaryResponse> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID disciplineId,
            @RequestParam(required = false) UUID lessonId,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(defaultValue = "date") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return studyService.searchSummaries(
                new SummarySearchFilter(q, disciplineId, lessonId, tags, sortBy, sortDir, page, size)
        );
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obter resumo por ID")
    public SummaryResponse get(@PathVariable UUID id) {
        return studyService.getSummary(id);
    }

    @GetMapping("/by-lesson/{lessonId}")
    @Operation(summary = "Obter resumo vinculado a uma aula especifica")
    public SummaryResponse getByLesson(@PathVariable UUID lessonId) {
        return studyService.getSummaryByLesson(lessonId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar resumo vinculado a uma aula (com opcao de substituir resumo existente)")
    public SummaryResponse create(@Valid @RequestBody SummaryUpsertRequest request) {
        return studyService.createOrReplaceSummary(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar resumo existente e suas tags")
    public SummaryResponse update(@PathVariable UUID id, @Valid @RequestBody SummaryUpdateRequest request) {
        return studyService.updateSummary(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Excluir resumo")
    public void delete(@PathVariable UUID id) {
        studyService.deleteSummary(id);
    }
}
