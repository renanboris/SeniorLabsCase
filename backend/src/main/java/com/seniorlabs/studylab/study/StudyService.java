package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.common.ApiException;
import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.graph.GraphDtos.ConceptRelation;
import com.seniorlabs.studylab.graph.GraphDtos.SyncConceptCommand;
import com.seniorlabs.studylab.graph.GraphService;
import com.seniorlabs.studylab.study.dto.DisciplineDtos.*;
import com.seniorlabs.studylab.study.dto.LessonDtos.*;
import com.seniorlabs.studylab.study.dto.SearchDtos.*;
import com.seniorlabs.studylab.study.dto.SummaryDtos.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

@Service
public class StudyService {

    private static final List<String> DEFAULT_PALETTE = List.of(
            "#0D9488", "#2563EB", "#7C3AED", "#D97706", "#DC2626", "#059669"
    );

    private final StudyRepository repository;
    private final GraphService graphService;

    public StudyService(StudyRepository repository, GraphService graphService) {
        this.repository = repository;
        this.graphService = graphService;
    }

    // ==================== DISCIPLINES ====================

    public List<DisciplineResponse> listDisciplines() {
        return repository.findAllDisciplines();
    }

    public DisciplineResponse getDiscipline(UUID id) {
        return repository.findDisciplineById(id)
                .orElseThrow(() -> ApiException.notFound("Disciplina não encontrada."));
    }

    @Transactional
    public DisciplineResponse createDiscipline(DisciplineRequest req) {
        String cleanName = req.name().trim();
        if (repository.existsDisciplineWithNormalizedName(cleanName, null)) {
            throw ApiException.conflict("Já existe uma disciplina cadastrada com o nome '" + cleanName + "'.");
        }
        String color = (req.colorHex() == null || req.colorHex().isBlank())
                ? DEFAULT_PALETTE.get(Math.floorMod(cleanName.hashCode(), DEFAULT_PALETTE.size()))
                : req.colorHex();
        UUID id = repository.insertDiscipline(cleanName, trimOrNull(req.description()), color);
        return getDiscipline(id);
    }

    @Transactional
    public DisciplineResponse updateDiscipline(UUID id, DisciplineRequest req) {
        DisciplineResponse current = getDiscipline(id);
        String cleanName = req.name().trim();
        if (repository.existsDisciplineWithNormalizedName(cleanName, id)) {
            throw ApiException.conflict("Já existe outra disciplina cadastrada com o nome '" + cleanName + "'.");
        }
        String color = (req.colorHex() == null || req.colorHex().isBlank()) ? current.colorHex() : req.colorHex();
        repository.updateDiscipline(id, cleanName, trimOrNull(req.description()), color);
        return getDiscipline(id);
    }

    @Transactional
    public void deleteDiscipline(UUID id) {
        if (repository.deleteDiscipline(id) == 0) {
            throw ApiException.notFound("Disciplina não encontrada.");
        }
        repository.pruneOrphanTags();
        graphService.pruneOrphans();
    }

    // ==================== LESSONS ====================

    public List<LessonResponse> listLessons(UUID disciplineId) {
        return repository.findLessons(disciplineId);
    }

    public LessonResponse getLesson(UUID id) {
        return repository.findLessonById(id)
                .orElseThrow(() -> ApiException.notFound("Aula não encontrada."));
    }

    @Transactional
    public LessonResponse createLesson(LessonRequest req) {
        getDiscipline(req.disciplineId());
        int order = req.lessonOrder() != null ? req.lessonOrder() : repository.nextLessonOrder(req.disciplineId());
        UUID id = repository.insertLesson(req.disciplineId(), req.title().trim(), order, req.lessonDate());
        return getLesson(id);
    }

    @Transactional
    public LessonResponse updateLesson(UUID id, LessonRequest req) {
        LessonResponse existing = getLesson(id);
        getDiscipline(req.disciplineId());
        int order = req.lessonOrder() != null ? req.lessonOrder() : existing.lessonOrder();
        repository.updateLesson(id, req.disciplineId(), req.title().trim(), order, req.lessonDate());
        return getLesson(id);
    }

    @Transactional
    public void deleteLesson(UUID id) {
        if (repository.deleteLesson(id) == 0) {
            throw ApiException.notFound("Aula não encontrada.");
        }
        repository.pruneOrphanTags();
        graphService.pruneOrphans();
    }

    // ==================== SUMMARIES ====================

    public PagedResponse<SummaryResponse> searchSummaries(SummarySearchFilter filter) {
        List<String> normalizedTags = normalizeTags(filter.tags());
        SummarySearchFilter cleanFilter = new SummarySearchFilter(
                filter.query(),
                filter.disciplineId(),
                filter.lessonId(),
                normalizedTags,
                filter.sortBy(),
                filter.sortDir(),
                filter.page(),
                filter.size()
        );
        return repository.searchSummaries(cleanFilter);
    }

    public SummaryResponse getSummary(UUID id) {
        return repository.findSummaryById(id)
                .orElseThrow(() -> ApiException.notFound("Resumo não encontrado."));
    }

    public SummaryResponse getSummaryByLesson(UUID lessonId) {
        return repository.findSummaryByLessonId(lessonId)
                .orElseThrow(() -> ApiException.notFound("Esta aula ainda não possui um resumo cadastrado."));
    }

    @Transactional
    public SummaryResponse createOrReplaceSummary(SummaryUpsertRequest req) {
        getLesson(req.lessonId());

        String cleanContent = req.content().trim();
        int wordCount = TextMetrics.countWords(cleanContent);
        int charCount = TextMetrics.countChars(cleanContent);
        int readingMinutes = TextMetrics.estimateReadingMinutes(wordCount);
        String sourceType = normalizeSourceType(req.sourceType());
        List<String> cleanTags = normalizeTags(req.tags());

        Optional<UUID> existingId = repository.findSummaryIdByLessonId(req.lessonId());
        UUID summaryId;
        if (existingId.isPresent()) {
            if (!req.overwriteExisting()) {
                throw ApiException.conflict(
                        "Esta aula já possui um resumo vinculado. Edite o resumo existente ou confirme a substituição."
                );
            }
            summaryId = existingId.get();
            repository.updateSummary(
                    summaryId, req.title().trim(), cleanContent, sourceType, trimOrNull(req.sourceFilename()),
                    wordCount, charCount, readingMinutes, req.promptTokens(), req.replyTokens(), trimOrNull(req.aiModel())
            );
        } else {
            summaryId = repository.insertSummary(
                    req.lessonId(), req.title().trim(), cleanContent, sourceType, trimOrNull(req.sourceFilename()),
                    wordCount, charCount, readingMinutes, req.promptTokens(), req.replyTokens(), trimOrNull(req.aiModel())
            );
        }

        repository.replaceSummaryTags(summaryId, cleanTags);
        syncGraph(summaryId, req.concepts(), req.relations(), cleanTags);
        return getSummary(summaryId);
    }

    @Transactional
    public SummaryResponse updateSummary(UUID id, SummaryUpdateRequest req) {
        getSummary(id);
        String cleanContent = req.content().trim();
        int wordCount = TextMetrics.countWords(cleanContent);
        int charCount = TextMetrics.countChars(cleanContent);
        int readingMinutes = TextMetrics.estimateReadingMinutes(wordCount);
        List<String> cleanTags = normalizeTags(req.tags());
        String sourceType = (req.sourceType() != null && !req.sourceType().isBlank())
                ? normalizeSourceType(req.sourceType())
                : null;

        repository.updateSummary(
                id, req.title().trim(), cleanContent, sourceType, trimOrNull(req.sourceFilename()),
                wordCount, charCount, readingMinutes, req.promptTokens(), req.replyTokens(), trimOrNull(req.aiModel())
        );
        repository.replaceSummaryTags(id, cleanTags);

        // Preserva conceitos/arestas de IA quando a edicao for apenas manual (sem nova extracao de IA)
        if (req.concepts() != null || req.relations() != null) {
            syncGraph(id, req.concepts(), req.relations(), cleanTags);
        } else {
            graphService.syncSummaryTagsPreservingAiConcepts(id, cleanTags);
        }
        return getSummary(id);
    }

    @Transactional
    public void deleteSummary(UUID id) {
        if (repository.deleteSummary(id) == 0) {
            throw ApiException.notFound("Resumo não encontrado.");
        }
        repository.pruneOrphanTags();
        graphService.pruneOrphans();
    }

    public List<TagStatResponse> listTags() {
        return repository.findAllTagsWithStats();
    }

    private void syncGraph(
            UUID summaryId,
            List<String> concepts,
            List<ConceptRelationInput> relations,
            List<String> cleanTags
    ) {
        List<ConceptRelation> mappedRelations = relations == null ? List.of() : relations.stream()
                .filter(Objects::nonNull)
                .map(r -> new ConceptRelation(r.source(), r.target(), r.label()))
                .toList();
        graphService.syncSummaryGraph(new SyncConceptCommand(summaryId, concepts, mappedRelations, cleanTags));
    }

    private List<String> normalizeTags(List<String> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) {
            return List.of();
        }
        // Deduplica por chave sem acento, preservando a grafia acentuada pt-BR quando disponivel
        Map<String, String> uniqueByKey = new LinkedHashMap<>();
        for (String tag : rawTags) {
            String clean = TextMetrics.normalizeTag(tag);
            if (!clean.isBlank() && clean.length() <= 60) {
                String key = TextMetrics.normalizeTagKey(clean);
                uniqueByKey.merge(key, clean, (existing, candidate) ->
                        !existing.equals(key) ? existing : candidate);
            }
        }
        return new ArrayList<>(uniqueByKey.values());
    }

    private String normalizeSourceType(String raw) {
        if (raw == null || raw.isBlank()) {
            return "MANUAL";
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        return switch (upper) {
            case "FILE_AI", "TOPIC_AI", "MANUAL" -> upper;
            default -> "MANUAL";
        };
    }

    private String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }
}
