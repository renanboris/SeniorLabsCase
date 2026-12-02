package com.seniorlabs.studylab.ai;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.seniorlabs.studylab.ai.dto.AiDtos.AiJobResponse;
import com.seniorlabs.studylab.ai.dto.AiDtos.ConceptRelationDto;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public class AiJobRepository {

    private final JdbcClient jdbc;
    private final ObjectMapper objectMapper;

    public AiJobRepository(JdbcClient jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public UUID createJob(UUID lessonId, String mode, String initialStage) {
        return jdbc.sql("""
                        INSERT INTO ai_generation_jobs (lesson_id, mode, status, progress_pct, stage_label)
                        VALUES (:lessonId, :mode, 'PENDING', 5, :stageLabel)
                        RETURNING id
                        """)
                .param("lessonId", lessonId)
                .param("mode", mode)
                .param("stageLabel", initialStage)
                .query(UUID.class)
                .single();
    }

    public void updateProgress(UUID id, int progressPct, String stageLabel) {
        jdbc.sql("""
                        UPDATE ai_generation_jobs
                           SET status = 'PROCESSING',
                               progress_pct = :progressPct,
                               stage_label = :stageLabel
                         WHERE id = :id AND status NOT IN ('CANCELLED', 'COMPLETED', 'FAILED')
                        """)
                .param("id", id)
                .param("progressPct", Math.min(99, Math.max(0, progressPct)))
                .param("stageLabel", stageLabel)
                .update();
    }

    public void markCompleted(
            UUID id,
            String strategy,
            String suggestedTitle,
            String resultMarkdown,
            List<String> suggestedTags,
            List<String> concepts,
            List<ConceptRelationDto> relations,
            int promptTokens,
            int replyTokens,
            long latencyMs,
            String aiModel
    ) {
        String tagsJson = toJson(suggestedTags);
        String graphPayloadJson = toJson(new GraphMetadataPayload(concepts, relations));

        jdbc.sql("""
                        UPDATE ai_generation_jobs
                           SET status = 'COMPLETED',
                               progress_pct = 100,
                               stage_label = 'Resumo gerado com sucesso',
                               strategy = :strategy,
                               suggested_title = :suggestedTitle,
                               result_markdown = :resultMarkdown,
                               suggested_tags = :suggestedTags,
                               extracted_concepts = :extractedConcepts,
                               prompt_tokens = :promptTokens,
                               reply_tokens = :replyTokens,
                               latency_ms = :latencyMs,
                               ai_model = :aiModel,
                               completed_at = NOW()
                         WHERE id = :id AND status <> 'CANCELLED'
                        """)
                .param("id", id)
                .param("strategy", strategy)
                .param("suggestedTitle", suggestedTitle)
                .param("resultMarkdown", resultMarkdown)
                .param("suggestedTags", tagsJson)
                .param("extractedConcepts", graphPayloadJson)
                .param("promptTokens", promptTokens)
                .param("replyTokens", replyTokens)
                .param("latencyMs", latencyMs)
                .param("aiModel", aiModel)
                .update();
    }

    public void markFailed(UUID id, String errorMessage) {
        jdbc.sql("""
                        UPDATE ai_generation_jobs
                           SET status = 'FAILED',
                               stage_label = 'Falha ao gerar resumo',
                               error_message = :errorMessage,
                               completed_at = NOW()
                         WHERE id = :id AND status <> 'CANCELLED'
                        """)
                .param("id", id)
                .param("errorMessage", errorMessage)
                .update();
    }

    public void markCancelled(UUID id) {
        jdbc.sql("""
                        UPDATE ai_generation_jobs
                           SET status = 'CANCELLED',
                               stage_label = 'Cancelado pelo usuário',
                               completed_at = NOW()
                         WHERE id = :id AND status IN ('PENDING', 'PROCESSING')
                        """)
                .param("id", id)
                .update();
    }

    public int markOrphanJobsAsFailed() {
        return jdbc.sql("""
                        UPDATE ai_generation_jobs
                           SET status = 'FAILED',
                               stage_label = 'Processamento interrompido',
                               error_message = 'O processamento foi interrompido por uma reinicialização do servidor. Tente novamente.',
                               completed_at = NOW()
                         WHERE status IN ('PENDING', 'PROCESSING')
                        """)
                .update();
    }

    public Optional<AiJobResponse> findById(UUID id) {
        return jdbc.sql("""
                        SELECT id, lesson_id, mode, status, progress_pct, stage_label, strategy,
                               suggested_title, result_markdown, suggested_tags, extracted_concepts,
                               prompt_tokens, reply_tokens, latency_ms, ai_model, error_message,
                               created_at, completed_at
                          FROM ai_generation_jobs
                         WHERE id = :id
                        """)
                .param("id", id)
                .query(this::mapRow)
                .optional();
    }

    private AiJobResponse mapRow(ResultSet rs, int rowNum) throws SQLException {
        List<String> tags = fromJsonList(rs.getString("suggested_tags"));
        GraphMetadataPayload graphMeta = fromJsonGraph(rs.getString("extracted_concepts"));

        return new AiJobResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("lesson_id", UUID.class),
                rs.getString("mode"),
                rs.getString("status"),
                rs.getInt("progress_pct"),
                rs.getString("stage_label"),
                rs.getString("strategy"),
                rs.getString("suggested_title"),
                rs.getString("result_markdown"),
                tags,
                graphMeta.concepts(),
                graphMeta.relations(),
                rs.getInt("prompt_tokens"),
                rs.getInt("reply_tokens"),
                rs.getLong("latency_ms"),
                rs.getString("ai_model"),
                rs.getString("error_message"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("completed_at"))
        );
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            return "[]";
        }
    }

    private List<String> fromJsonList(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<>() {});
        } catch (Exception e) {
            return List.of();
        }
    }

    private GraphMetadataPayload fromJsonGraph(String json) {
        if (json == null || json.isBlank()) {
            return new GraphMetadataPayload(List.of(), List.of());
        }
        try {
            GraphMetadataPayload parsed = objectMapper.readValue(json, GraphMetadataPayload.class);
            return new GraphMetadataPayload(
                    parsed.concepts() == null ? List.of() : parsed.concepts(),
                    parsed.relations() == null ? List.of() : parsed.relations()
            );
        } catch (Exception e) {
            return new GraphMetadataPayload(List.of(), List.of());
        }
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private record GraphMetadataPayload(List<String> concepts, List<ConceptRelationDto> relations) {}
}
