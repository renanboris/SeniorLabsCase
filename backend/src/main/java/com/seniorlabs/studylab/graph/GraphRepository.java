package com.seniorlabs.studylab.graph;

import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.graph.GraphDtos.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.*;

/**
 * Repositorio SQL explicito (JdbcClient) para o Grafo de Conhecimento de Estudos no PostgreSQL.
 */
@Repository
public class GraphRepository {

    private final JdbcClient jdbc;

    public GraphRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public UUID upsertConcept(String name, String category) {
        String cleanName = name.trim();
        if (cleanName.length() > 115) {
            cleanName = cleanName.substring(0, 115);
        }
        String normalized = TextMetrics.normalizeKey(cleanName);
        return jdbc.sql("""
                        INSERT INTO concepts (name, normalized_name, category)
                        VALUES (:name, :normalized, :category)
                        ON CONFLICT (normalized_name)
                        DO UPDATE SET name = CASE
                            WHEN length(EXCLUDED.name) > length(concepts.name) THEN EXCLUDED.name
                            ELSE concepts.name
                        END
                        RETURNING id
                        """)
                .param("name", cleanName)
                .param("normalized", normalized)
                .param("category", category)
                .query(UUID.class)
                .single();
    }

    public void clearSummaryConceptsAndEdges(UUID summaryId) {
        jdbc.sql("DELETE FROM summary_concepts WHERE summary_id = :summaryId")
                .param("summaryId", summaryId)
                .update();
        jdbc.sql("DELETE FROM concept_edges WHERE summary_id = :summaryId")
                .param("summaryId", summaryId)
                .update();
    }

    public void clearSummaryTagConceptsOnly(UUID summaryId) {
        jdbc.sql("""
                        DELETE FROM summary_concepts sc
                         USING concepts c
                         WHERE sc.concept_id = c.id
                           AND sc.summary_id = :summaryId
                           AND c.category = 'TAG'
                        """)
                .param("summaryId", summaryId)
                .update();
    }

    public Set<String> findAiConceptKeysForSummary(UUID summaryId) {
        List<String> keys = jdbc.sql("""
                        SELECT c.normalized_name
                          FROM summary_concepts sc
                          JOIN concepts c ON c.id = sc.concept_id
                         WHERE sc.summary_id = :summaryId
                           AND c.category <> 'TAG'
                        """)
                .param("summaryId", summaryId)
                .query(String.class)
                .list();
        return new HashSet<>(keys);
    }

    public void linkSummaryConcept(UUID summaryId, UUID conceptId, double weight) {
        jdbc.sql("""
                        INSERT INTO summary_concepts (summary_id, concept_id, weight)
                        VALUES (:summaryId, :conceptId, :weight)
                        ON CONFLICT (summary_id, concept_id) DO UPDATE SET weight = EXCLUDED.weight
                        """)
                .param("summaryId", summaryId)
                .param("conceptId", conceptId)
                .param("weight", weight)
                .update();
    }

    public void upsertConceptEdge(UUID sourceId, UUID targetId, String label, UUID summaryId) {
        if (sourceId.equals(targetId)) {
            return;
        }
        String cleanLabel = (label == null || label.isBlank()) ? "relaciona-se com" : label.trim();
        if (cleanLabel.length() > 75) {
            cleanLabel = cleanLabel.substring(0, 75);
        }
        jdbc.sql("""
                        INSERT INTO concept_edges (source_concept_id, target_concept_id, relation_label, summary_id)
                        VALUES (:sourceId, :targetId, :label, :summaryId)
                        ON CONFLICT (source_concept_id, target_concept_id, relation_label) DO NOTHING
                        """)
                .param("sourceId", sourceId)
                .param("targetId", targetId)
                .param("label", cleanLabel)
                .param("summaryId", summaryId)
                .update();
    }

    public void pruneOrphanConcepts() {
        jdbc.sql("""
                        DELETE FROM concepts c
                         WHERE NOT EXISTS (SELECT 1 FROM summary_concepts sc WHERE sc.concept_id = c.id)
                           AND NOT EXISTS (SELECT 1 FROM concept_edges ce WHERE ce.source_concept_id = c.id OR ce.target_concept_id = c.id)
                        """).update();
    }

    public KnowledgeGraphResponse fetchKnowledgeGraph(UUID disciplineId) {
        Map<String, GraphNodeBuilder> nodeMap = new LinkedHashMap<>();
        List<GraphEdge> edges = new ArrayList<>();
        Set<String> edgeKeys = new HashSet<>();

        // 1. Disciplinas
        String discSql = """
                SELECT id, name, description, color_hex
                  FROM disciplines
                 WHERE (:disciplineId::uuid IS NULL OR id = :disciplineId::uuid)
                 ORDER BY name ASC
                """;
        var disciplines = jdbc.sql(discSql)
                .param("disciplineId", disciplineId)
                .query((rs, rowNum) -> new DisciplineRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getString("description"),
                        rs.getString("color_hex")
                ))
                .list();

        for (DisciplineRow d : disciplines) {
            String nodeId = "disc:" + d.id();
            nodeMap.put(nodeId, new GraphNodeBuilder(
                    nodeId, d.id().toString(), d.name(), "DISCIPLINE", d.colorHex(),
                    d.description() != null ? d.description() : "Disciplina"
            ));
        }

        // 2. Resumos (e arestas Disciplina -> Resumo)
        String sumSql = """
                SELECT s.id, s.title, s.word_count, l.title AS lesson_title,
                       d.id AS discipline_id, d.color_hex
                  FROM summaries s
                  JOIN lessons l ON l.id = s.lesson_id
                  JOIN disciplines d ON d.id = l.discipline_id
                 WHERE (:disciplineId::uuid IS NULL OR d.id = :disciplineId::uuid)
                 ORDER BY s.updated_at DESC
                 LIMIT 80
                """;
        var summaries = jdbc.sql(sumSql)
                .param("disciplineId", disciplineId)
                .query((rs, rowNum) -> new SummaryRow(
                        rs.getObject("id", UUID.class),
                        rs.getString("title"),
                        rs.getInt("word_count"),
                        rs.getString("lesson_title"),
                        rs.getObject("discipline_id", UUID.class),
                        rs.getString("color_hex")
                ))
                .list();

        Set<UUID> summaryIds = new HashSet<>();
        for (SummaryRow s : summaries) {
            summaryIds.add(s.id());
            String sumNodeId = "sum:" + s.id();
            String discNodeId = "disc:" + s.disciplineId();
            nodeMap.put(sumNodeId, new GraphNodeBuilder(
                    sumNodeId, s.id().toString(), s.title(), "SUMMARY", s.colorHex(),
                    s.lessonTitle() + " · " + s.wordCount() + " palavras"
            ));
            addEdge(edges, edgeKeys, nodeMap, discNodeId, sumNodeId, "aula", "HIERARCHY");
        }

        // 3. Conceitos vinculados aos resumos
        if (!summaryIds.isEmpty()) {
            String conceptSql = """
                    SELECT c.id, c.name, c.category, sc.summary_id
                      FROM summary_concepts sc
                      JOIN concepts c ON c.id = sc.concept_id
                      JOIN summaries s ON s.id = sc.summary_id
                      JOIN lessons l ON l.id = s.lesson_id
                     WHERE (:disciplineId::uuid IS NULL OR l.discipline_id = :disciplineId::uuid)
                    """;
            var summaryConcepts = jdbc.sql(conceptSql)
                    .param("disciplineId", disciplineId)
                    .query((rs, rowNum) -> new ConceptLinkRow(
                            rs.getObject("id", UUID.class),
                            rs.getString("name"),
                            rs.getString("category"),
                            rs.getObject("summary_id", UUID.class)
                    ))
                    .list();

            Set<UUID> conceptIds = new HashSet<>();
            for (ConceptLinkRow row : summaryConcepts) {
                if (!summaryIds.contains(row.summaryId())) {
                    continue;
                }
                conceptIds.add(row.conceptId());
                String conceptNodeId = "concept:" + row.conceptId();
                nodeMap.computeIfAbsent(conceptNodeId, k -> new GraphNodeBuilder(
                        conceptNodeId, row.conceptId().toString(), row.name(), "CONCEPT",
                        "TAG".equals(row.category()) ? "#6366F1" : "#F59E0B",
                        "TAG".equals(row.category()) ? "Palavra-chave" : "Conceito extraido por IA"
                ));
                addEdge(edges, edgeKeys, nodeMap, "sum:" + row.summaryId(), conceptNodeId, "aborda", "COVERS");
            }

            // 4. Arestas semanticas entre conceitos (extraidas pela IA)
            if (!conceptIds.isEmpty()) {
                String edgeSql = """
                        SELECT ce.id, ce.source_concept_id, ce.target_concept_id, ce.relation_label,
                               cs.name AS source_name, ct.name AS target_name
                          FROM concept_edges ce
                          JOIN concepts cs ON cs.id = ce.source_concept_id
                          JOIN concepts ct ON ct.id = ce.target_concept_id
                         WHERE ce.summary_id IS NULL
                            OR ce.summary_id IN (
                                SELECT s.id
                                  FROM summaries s
                                  JOIN lessons l ON l.id = s.lesson_id
                                 WHERE (:disciplineId::uuid IS NULL OR l.discipline_id = :disciplineId::uuid)
                            )
                        """;
                var semanticEdges = jdbc.sql(edgeSql)
                        .param("disciplineId", disciplineId)
                        .query((rs, rowNum) -> new SemanticEdgeRow(
                                rs.getObject("source_concept_id", UUID.class),
                                rs.getObject("target_concept_id", UUID.class),
                                rs.getString("relation_label"),
                                rs.getString("source_name"),
                                rs.getString("target_name")
                        ))
                        .list();

                for (SemanticEdgeRow se : semanticEdges) {
                    String srcNode = "concept:" + se.sourceId();
                    String tgtNode = "concept:" + se.targetId();
                    nodeMap.computeIfAbsent(srcNode, k -> new GraphNodeBuilder(
                            srcNode, se.sourceId().toString(), se.sourceName(), "CONCEPT", "#F59E0B", "Conceito relacionado"
                    ));
                    nodeMap.computeIfAbsent(tgtNode, k -> new GraphNodeBuilder(
                            tgtNode, se.targetId().toString(), se.targetName(), "CONCEPT", "#F59E0B", "Conceito relacionado"
                    ));
                    addEdge(edges, edgeKeys, nodeMap, srcNode, tgtNode, se.label(), "SEMANTIC");
                }
            }
        }

        List<GraphNode> nodes = nodeMap.values().stream().map(GraphNodeBuilder::build).toList();
        int discCount = (int) nodes.stream().filter(n -> "DISCIPLINE".equals(n.type())).count();
        int sumCount = (int) nodes.stream().filter(n -> "SUMMARY".equals(n.type())).count();
        int conceptCount = (int) nodes.stream().filter(n -> "CONCEPT".equals(n.type())).count();

        return new KnowledgeGraphResponse(
                nodes,
                edges,
                new GraphStats(discCount, sumCount, conceptCount, edges.size())
        );
    }

    private void addEdge(
            List<GraphEdge> edges,
            Set<String> edgeKeys,
            Map<String, GraphNodeBuilder> nodeMap,
            String source,
            String target,
            String label,
            String type
    ) {
        if (!nodeMap.containsKey(source) || !nodeMap.containsKey(target)) {
            return;
        }
        String key = source + "->" + target + ":" + label;
        if (edgeKeys.add(key)) {
            edges.add(new GraphEdge("e-" + edges.size(), source, target, label, type));
            nodeMap.get(source).incrementDegree();
            nodeMap.get(target).incrementDegree();
        }
    }

    private record DisciplineRow(UUID id, String name, String description, String colorHex) {}
    private record SummaryRow(UUID id, String title, int wordCount, String lessonTitle, UUID disciplineId, String colorHex) {}
    private record ConceptLinkRow(UUID conceptId, String name, String category, UUID summaryId) {}
    private record SemanticEdgeRow(UUID sourceId, UUID targetId, String label, String sourceName, String targetName) {}

    private static final class GraphNodeBuilder {
        private final String id;
        private final String entityId;
        private final String label;
        private final String type;
        private final String colorHex;
        private final String subtitle;
        private int degree = 0;

        GraphNodeBuilder(String id, String entityId, String label, String type, String colorHex, String subtitle) {
            this.id = id;
            this.entityId = entityId;
            this.label = label;
            this.type = type;
            this.colorHex = colorHex;
            this.subtitle = subtitle;
        }

        void incrementDegree() {
            this.degree++;
        }

        GraphNode build() {
            return new GraphNode(id, entityId, label, type, colorHex, subtitle, degree);
        }
    }
}
