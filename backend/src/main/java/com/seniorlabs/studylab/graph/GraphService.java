package com.seniorlabs.studylab.graph;

import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.graph.GraphDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class GraphService {

    private final GraphRepository graphRepository;

    public GraphService(GraphRepository graphRepository) {
        this.graphRepository = graphRepository;
    }

    @Transactional
    public void syncSummaryGraph(SyncConceptCommand command) {
        graphRepository.clearSummaryConceptsAndEdges(command.summaryId());

        Map<String, UUID> conceptIdsByKey = new HashMap<>();

        // 1. Conceitos explicitos extraidos pela IA
        if (command.concepts() != null) {
            for (String concept : command.concepts()) {
                if (concept == null || concept.isBlank()) {
                    continue;
                }
                String key = TextMetrics.normalizeKey(concept);
                if (!key.isBlank()) {
                    UUID conceptId = graphRepository.upsertConcept(concept, "CONCEITO");
                    conceptIdsByKey.put(key, conceptId);
                    graphRepository.linkSummaryConcept(command.summaryId(), conceptId, 1.0);
                }
            }
        }

        // 2. Tags do resumo entram no grafo APENAS como fallback (resumos manuais sem conceitos da IA),
        // evitando nos soltos/duplicados (ex.: "algoritmos" ao lado de "Algoritmo").
        if (conceptIdsByKey.isEmpty() && command.fallbackTags() != null) {
            for (String tag : command.fallbackTags()) {
                String clean = TextMetrics.normalizeTag(tag);
                if (clean.isBlank()) {
                    continue;
                }
                String key = TextMetrics.normalizeKey(clean.replace('-', ' '));
                if (findExistingConceptId(conceptIdsByKey, key) == null) {
                    String display = clean.replace('-', ' ');
                    UUID conceptId = graphRepository.upsertConcept(display, "TAG");
                    conceptIdsByKey.put(key, conceptId);
                    graphRepository.linkSummaryConcept(command.summaryId(), conceptId, 0.8);
                }
            }
        }

        // 3. Relacoes semanticas direcionadas extraidas pela IA (reaproveitando singular/plural)
        if (command.relations() != null) {
            for (ConceptRelation rel : command.relations()) {
                if (rel == null || rel.source() == null || rel.target() == null
                        || rel.source().isBlank() || rel.target().isBlank()) {
                    continue;
                }
                UUID sourceId = resolveOrUpsertConcept(conceptIdsByKey, rel.source());
                UUID targetId = resolveOrUpsertConcept(conceptIdsByKey, rel.target());
                graphRepository.linkSummaryConcept(command.summaryId(), sourceId, 1.0);
                graphRepository.linkSummaryConcept(command.summaryId(), targetId, 1.0);
                graphRepository.upsertConceptEdge(sourceId, targetId, rel.label(), command.summaryId());
            }
        }

        graphRepository.pruneOrphanConcepts();
    }

    /**
     * Atualiza apenas os nos de tags de um resumo editado manualmente,
     * preservando integralmente os conceitos e relacoes semanticas extraidos pela IA.
     */
    @Transactional
    public void syncSummaryTagsPreservingAiConcepts(UUID summaryId, List<String> cleanTags) {
        graphRepository.clearSummaryTagConceptsOnly(summaryId);
        var existingAiKeys = graphRepository.findAiConceptKeysForSummary(summaryId);

        // So usa tags como fallback quando o resumo nao possui conceitos de IA
        if (existingAiKeys.isEmpty() && cleanTags != null) {
            for (String tag : cleanTags) {
                String clean = TextMetrics.normalizeTag(tag);
                if (clean.isBlank()) {
                    continue;
                }
                UUID conceptId = graphRepository.upsertConcept(clean.replace('-', ' '), "TAG");
                graphRepository.linkSummaryConcept(summaryId, conceptId, 0.8);
            }
        }
        graphRepository.pruneOrphanConcepts();
    }

    private UUID resolveOrUpsertConcept(Map<String, UUID> conceptIdsByKey, String rawName) {
        String key = TextMetrics.normalizeKey(rawName);
        UUID existing = findExistingConceptId(conceptIdsByKey, key);
        if (existing != null) {
            return existing;
        }
        UUID created = graphRepository.upsertConcept(rawName, "CONCEITO");
        conceptIdsByKey.put(key, created);
        return created;
    }

    private UUID findExistingConceptId(Map<String, UUID> conceptIdsByKey, String key) {
        if (conceptIdsByKey.containsKey(key)) {
            return conceptIdsByKey.get(key);
        }
        // Tolerancia simples a singular/plural em portugues (ex.: "algoritmo" <-> "algoritmos")
        if (key.length() >= 4 && conceptIdsByKey.containsKey(key + "s")) {
            return conceptIdsByKey.get(key + "s");
        }
        if (key.length() >= 5 && key.endsWith("s")) {
            String singular = key.substring(0, key.length() - 1);
            if (conceptIdsByKey.containsKey(singular)) {
                return conceptIdsByKey.get(singular);
            }
        }
        return null;
    }

    @Transactional
    public void pruneOrphans() {
        graphRepository.pruneOrphanConcepts();
    }

    public KnowledgeGraphResponse getKnowledgeGraph(UUID disciplineId) {
        return graphRepository.fetchKnowledgeGraph(disciplineId);
    }
}
