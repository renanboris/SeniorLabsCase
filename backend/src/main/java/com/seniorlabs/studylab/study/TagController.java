package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.study.dto.SummaryDtos.TagStatResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tags")
@Tag(name = "Tags", description = "Listagem de palavras-chave disponiveis nos resumos")
public class TagController {

    private final StudyService studyService;

    public TagController(StudyService studyService) {
        this.studyService = studyService;
    }

    @GetMapping
    @Operation(summary = "Listar todas as tags em uso com quantidade de resumos")
    public List<TagStatResponse> listTags() {
        return studyService.listTags();
    }
}
