package com.seniorlabs.studylab.graph;

import com.seniorlabs.studylab.graph.GraphDtos.KnowledgeGraphResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/graph")
@Tag(name = "Grafo de Conhecimento", description = "Mapa semantico de disciplinas, resumos, tags e conceitos extraidos pela IA")
public class GraphController {

    private final GraphService graphService;

    public GraphController(GraphService graphService) {
        this.graphService = graphService;
    }

    @GetMapping
    @Operation(
            summary = "Obter Grafo de Conhecimento de Estudos",
            description = "Retorna nos (disciplinas, resumos e conceitos/tags) e arestas hierarquicas e semanticas."
    )
    public KnowledgeGraphResponse getGraph(@RequestParam(required = false) UUID disciplineId) {
        return graphService.getKnowledgeGraph(disciplineId);
    }
}
