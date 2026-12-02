package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.study.dto.DisciplineDtos.DisciplineRequest;
import com.seniorlabs.studylab.study.dto.DisciplineDtos.DisciplineResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/disciplines")
@Tag(name = "Disciplinas", description = "CRUD de disciplinas do espaco de estudo")
public class DisciplineController {

    private final StudyService studyService;

    public DisciplineController(StudyService studyService) {
        this.studyService = studyService;
    }

    @GetMapping
    @Operation(summary = "Listar todas as disciplinas com contadores de aulas e resumos")
    public List<DisciplineResponse> list() {
        return studyService.listDisciplines();
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obter detalhes de uma disciplina")
    public DisciplineResponse get(@PathVariable UUID id) {
        return studyService.getDiscipline(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar nova disciplina")
    public DisciplineResponse create(@Valid @RequestBody DisciplineRequest request) {
        return studyService.createDiscipline(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar disciplina existente")
    public DisciplineResponse update(@PathVariable UUID id, @Valid @RequestBody DisciplineRequest request) {
        return studyService.updateDiscipline(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Excluir disciplina e suas aulas vinculadas")
    public void delete(@PathVariable UUID id) {
        studyService.deleteDiscipline(id);
    }
}
