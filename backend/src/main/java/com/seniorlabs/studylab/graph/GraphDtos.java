package com.seniorlabs.studylab.graph;

import java.util.List;
import java.util.UUID;

public final class GraphDtos {

    private GraphDtos() {}

    public record GraphNode(
            String id,
            String entityId,
            String label,
            String type,       // DISCIPLINE | SUMMARY | CONCEPT
            String colorHex,
            String subtitle,
            int degree
    ) {}

    public record GraphEdge(
            String id,
            String source,
            String target,
            String label,
            String type        // HIERARCHY | COVERS | SEMANTIC
    ) {}

    public record GraphStats(
            int disciplineCount,
            int summaryCount,
            int conceptCount,
            int edgeCount
    ) {}

    public record KnowledgeGraphResponse(
            List<GraphNode> nodes,
            List<GraphEdge> edges,
            GraphStats stats
    ) {}

    public record ConceptRelation(
            String source,
            String target,
            String label
    ) {}

    public record SyncConceptCommand(
            UUID summaryId,
            List<String> concepts,
            List<ConceptRelation> relations,
            List<String> fallbackTags
    ) {}
}
