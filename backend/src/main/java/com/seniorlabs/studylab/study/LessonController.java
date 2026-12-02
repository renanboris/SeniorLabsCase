package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.study.dto.LessonDtos.LessonRequest;
import com.seniorlabs.studylab.study.dto.LessonDtos.LessonResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lessons")
@Tag(name = "Aulas", description = "CRUD de aulas vinculadas a disciplinas (1:N)")
public class LessonController {

    private final StudyService studyService;

    public LessonController(StudyService studyService) {
        this.studyService = studyService;
    }

    @GetMapping
    @Operation(summary = "Listar aulas (opcionalmente filtrando por disciplina)")
    public List<LessonResponse> list(@RequestParam(required = false) UUID disciplineId) {
        return studyService.listLessons(disciplineId);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Obter detalhes de uma aula")
    public LessonResponse get(@PathVariable UUID id) {
        return studyService.getLesson(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Criar nova aula em uma disciplina")
    public LessonResponse create(@Valid @RequestBody LessonRequest request) {
        return studyService.createLesson(request);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar aula existente")
    public LessonResponse update(@PathVariable UUID id, @Valid @RequestBody LessonRequest request) {
        return studyService.updateLesson(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Excluir aula e seu resumo vinculado")
    public void delete(@PathVariable UUID id) {
        studyService.deleteLesson(id);
    }
}
