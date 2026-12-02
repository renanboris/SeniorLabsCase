package com.seniorlabs.studylab.study;

import com.seniorlabs.studylab.common.TextMetrics;
import com.seniorlabs.studylab.study.dto.DisciplineDtos.DisciplineResponse;
import com.seniorlabs.studylab.study.dto.LessonDtos.LessonResponse;
import com.seniorlabs.studylab.study.dto.SearchDtos.PagedResponse;
import com.seniorlabs.studylab.study.dto.SearchDtos.SummarySearchFilter;
import com.seniorlabs.studylab.study.dto.SummaryDtos.SummaryResponse;
import com.seniorlabs.studylab.study.dto.SummaryDtos.TagStatResponse;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Repositorio SQL explicito usando Spring JdbcClient (zero magia de ORM / N+1).
 * Utiliza PostgreSQL Full-Text Search nativo em portugues (pt_unaccent + GIN + ts_rank_cd + pg_trgm).
 */
@Repository
public class StudyRepository {

    private final JdbcClient jdbc;

    public StudyRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    // ==================== DISCIPLINES ====================

    public List<DisciplineResponse> findAllDisciplines() {
        String sql = """
                SELECT d.id, d.name, d.description, d.color_hex, d.created_at, d.updated_at,
                       COUNT(DISTINCT l.id) AS lesson_count,
                       COUNT(DISTINCT s.id) AS summary_count
                  FROM disciplines d
                  LEFT JOIN lessons l ON l.discipline_id = d.id
                  LEFT JOIN summaries s ON s.lesson_id = l.id
                 GROUP BY d.id
                 ORDER BY d.name ASC
                """;
        return jdbc.sql(sql).query(this::mapDiscipline).list();
    }

    public Optional<DisciplineResponse> findDisciplineById(UUID id) {
        String sql = """
                SELECT d.id, d.name, d.description, d.color_hex, d.created_at, d.updated_at,
                       COUNT(DISTINCT l.id) AS lesson_count,
                       COUNT(DISTINCT s.id) AS summary_count
                  FROM disciplines d
                  LEFT JOIN lessons l ON l.discipline_id = d.id
                  LEFT JOIN summaries s ON s.lesson_id = l.id
                 WHERE d.id = :id
                 GROUP BY d.id
                """;
        return jdbc.sql(sql).param("id", id).query(this::mapDiscipline).optional();
    }

    public UUID insertDiscipline(String name, String description, String colorHex) {
        return jdbc.sql("""
                        INSERT INTO disciplines (name, description, color_hex)
                        VALUES (:name, :description, :colorHex)
                        RETURNING id
                        """)
                .param("name", name)
                .param("description", description)
                .param("colorHex", colorHex)
                .query(UUID.class)
                .single();
    }

    public int updateDiscipline(UUID id, String name, String description, String colorHex) {
        return jdbc.sql("""
                        UPDATE disciplines
                           SET name = :name,
                               description = :description,
                               color_hex = :colorHex,
                               updated_at = NOW()
                         WHERE id = :id
                        """)
                .param("id", id)
                .param("name", name)
                .param("description", description)
                .param("colorHex", colorHex)
                .update();
    }

    public int deleteDiscipline(UUID id) {
        return jdbc.sql("DELETE FROM disciplines WHERE id = :id")
                .param("id", id)
                .update();
    }

    public boolean existsDisciplineWithNormalizedName(String name, UUID excludeId) {
        Long count = jdbc.sql("""
                        SELECT COUNT(*)
                          FROM disciplines
                         WHERE lower(immutable_unaccent(name)) = lower(immutable_unaccent(:name))
                           AND (:excludeId::uuid IS NULL OR id <> :excludeId::uuid)
                        """)
                .param("name", name)
                .param("excludeId", excludeId)
                .query(Long.class)
                .single();
        return count != null && count > 0;
    }

    public long countDisciplines() {
        return jdbc.sql("SELECT COUNT(*) FROM disciplines").query(Long.class).single();
    }

    // ==================== LESSONS ====================

    public List<LessonResponse> findLessons(UUID disciplineId) {
        String sql = """
                SELECT l.id, l.discipline_id, d.name AS discipline_name, d.color_hex AS discipline_color_hex,
                       l.title, l.lesson_order, l.lesson_date,
                       s.id AS summary_id,
                       l.created_at, l.updated_at
                  FROM lessons l
                  JOIN disciplines d ON d.id = l.discipline_id
                  LEFT JOIN summaries s ON s.lesson_id = l.id
                 WHERE (:disciplineId::uuid IS NULL OR l.discipline_id = :disciplineId::uuid)
                 ORDER BY d.name ASC, l.lesson_order ASC, l.created_at ASC
                """;
        return jdbc.sql(sql)
                .param("disciplineId", disciplineId)
                .query(this::mapLesson)
                .list();
    }

    public Optional<LessonResponse> findLessonById(UUID id) {
        String sql = """
                SELECT l.id, l.discipline_id, d.name AS discipline_name, d.color_hex AS discipline_color_hex,
                       l.title, l.lesson_order, l.lesson_date,
                       s.id AS summary_id,
                       l.created_at, l.updated_at
                  FROM lessons l
                  JOIN disciplines d ON d.id = l.discipline_id
                  LEFT JOIN summaries s ON s.lesson_id = l.id
                 WHERE l.id = :id
                """;
        return jdbc.sql(sql).param("id", id).query(this::mapLesson).optional();
    }

    public int nextLessonOrder(UUID disciplineId) {
        return jdbc.sql("SELECT COALESCE(MAX(lesson_order), 0) + 1 FROM lessons WHERE discipline_id = :disciplineId")
                .param("disciplineId", disciplineId)
                .query(Integer.class)
                .single();
    }

    public UUID insertLesson(UUID disciplineId, String title, int lessonOrder, LocalDate lessonDate) {
        return jdbc.sql("""
                        INSERT INTO lessons (discipline_id, title, lesson_order, lesson_date)
                        VALUES (:disciplineId, :title, :lessonOrder, :lessonDate)
                        RETURNING id
                        """)
                .param("disciplineId", disciplineId)
                .param("title", title)
                .param("lessonOrder", lessonOrder)
                .param("lessonDate", lessonDate)
                .query(UUID.class)
                .single();
    }

    public int updateLesson(UUID id, UUID disciplineId, String title, int lessonOrder, LocalDate lessonDate) {
        return jdbc.sql("""
                        UPDATE lessons
                           SET discipline_id = :disciplineId,
                               title = :title,
                               lesson_order = :lessonOrder,
                               lesson_date = :lessonDate,
                               updated_at = NOW()
                         WHERE id = :id
                        """)
                .param("id", id)
                .param("disciplineId", disciplineId)
                .param("title", title)
                .param("lessonOrder", lessonOrder)
                .param("lessonDate", lessonDate)
                .update();
    }

    public int deleteLesson(UUID id) {
        return jdbc.sql("DELETE FROM lessons WHERE id = :id")
                .param("id", id)
                .update();
    }

    // ==================== SUMMARIES & TAGS ====================

    public Optional<UUID> findSummaryIdByLessonId(UUID lessonId) {
        return jdbc.sql("SELECT id FROM summaries WHERE lesson_id = :lessonId")
                .param("lessonId", lessonId)
                .query(UUID.class)
                .optional();
    }

    public UUID insertSummary(
            UUID lessonId,
            String title,
            String content,
            String sourceType,
            String sourceFilename,
            int wordCount,
            int charCount,
            int readingMinutes,
            Integer promptTokens,
            Integer replyTokens,
            String aiModel
    ) {
        return jdbc.sql("""
                        INSERT INTO summaries (
                            lesson_id, title, content, source_type, source_filename,
                            word_count, char_count, reading_minutes,
                            prompt_tokens, reply_tokens, ai_model
                        )
                        VALUES (
                            :lessonId, :title, :content, :sourceType, :sourceFilename,
                            :wordCount, :charCount, :readingMinutes,
                            :promptTokens, :replyTokens, :aiModel
                        )
                        RETURNING id
                        """)
                .param("lessonId", lessonId)
                .param("title", title)
                .param("content", content)
                .param("sourceType", sourceType)
                .param("sourceFilename", sourceFilename)
                .param("wordCount", wordCount)
                .param("charCount", charCount)
                .param("readingMinutes", readingMinutes)
                .param("promptTokens", promptTokens)
                .param("replyTokens", replyTokens)
                .param("aiModel", aiModel)
                .query(UUID.class)
                .single();
    }

    public int updateSummary(
            UUID id,
            String title,
            String content,
            String sourceType,
            String sourceFilename,
            int wordCount,
            int charCount,
            int readingMinutes,
            Integer promptTokens,
            Integer replyTokens,
            String aiModel
    ) {
        return jdbc.sql("""
                        UPDATE summaries
                           SET title = :title,
                               content = :content,
                               source_type = COALESCE(:sourceType, source_type),
                               source_filename = COALESCE(:sourceFilename, source_filename),
                               word_count = :wordCount,
                               char_count = :charCount,
                               reading_minutes = :readingMinutes,
                               prompt_tokens = COALESCE(:promptTokens, prompt_tokens),
                               reply_tokens = COALESCE(:replyTokens, reply_tokens),
                               ai_model = COALESCE(:aiModel, ai_model),
                               updated_at = NOW()
                         WHERE id = :id
                        """)
                .param("id", id)
                .param("title", title)
                .param("content", content)
                .param("sourceType", sourceType)
                .param("sourceFilename", sourceFilename)
                .param("wordCount", wordCount)
                .param("charCount", charCount)
                .param("readingMinutes", readingMinutes)
                .param("promptTokens", promptTokens)
                .param("replyTokens", replyTokens)
                .param("aiModel", aiModel)
                .update();
    }

    public int deleteSummary(UUID id) {
        return jdbc.sql("DELETE FROM summaries WHERE id = :id")
                .param("id", id)
                .update();
    }

    public void replaceSummaryTags(UUID summaryId, List<String> normalizedTags) {
        jdbc.sql("DELETE FROM summary_tags WHERE summary_id = :summaryId")
                .param("summaryId", summaryId)
                .update();
        // Remove tags orfas antes de reinserir para permitir upgrade de grafia sem acento -> com acento
        pruneOrphanTags();

        for (String tagName : normalizedTags) {
            // Reaproveita tag existente equivalente sem acento (evita duplicatas "#logica" vs "#lógica")
            UUID tagId = jdbc.sql("""
                            SELECT id
                              FROM tags
                             WHERE lower(immutable_unaccent(name)) = lower(immutable_unaccent(:name))
                             ORDER BY (name = :name) DESC, length(name) DESC
                             LIMIT 1
                            """)
                    .param("name", tagName)
                    .query(UUID.class)
                    .optional()
                    .orElseGet(() -> jdbc.sql("""
                                    INSERT INTO tags (name)
                                    VALUES (:name)
                                    ON CONFLICT (name) DO UPDATE SET name = EXCLUDED.name
                                    RETURNING id
                                    """)
                            .param("name", tagName)
                            .query(UUID.class)
                            .single());

            jdbc.sql("""
                            INSERT INTO summary_tags (summary_id, tag_id)
                            VALUES (:summaryId, :tagId)
                            ON CONFLICT DO NOTHING
                            """)
                    .param("summaryId", summaryId)
                    .param("tagId", tagId)
                    .update();
        }

        // Garante sincronizacao do tsvector mesmo quando todas as tags sao removidas
        jdbc.sql("SELECT refresh_summary_search_vector(:summaryId)")
                .param("summaryId", summaryId)
                .query(Object.class)
                .optional();
    }

    public void pruneOrphanTags() {
        jdbc.sql("""
                        DELETE FROM tags t
                         WHERE NOT EXISTS (
                             SELECT 1 FROM summary_tags st WHERE st.tag_id = t.id
                         )
                        """).update();
    }

    public Optional<SummaryResponse> findSummaryById(UUID id) {
        String sql = """
                SELECT s.id, s.lesson_id, l.title AS lesson_title,
                       d.id AS discipline_id, d.name AS discipline_name, d.color_hex AS discipline_color_hex,
                       s.title, s.content,
                       LEFT(regexp_replace(s.content, '[#*`>_\\-]+', ' ', 'g'), 220) AS snippet,
                       COALESCE(
                           (SELECT array_agg(t.name ORDER BY t.name)
                              FROM summary_tags st JOIN tags t ON t.id = st.tag_id
                             WHERE st.summary_id = s.id),
                           ARRAY[]::varchar[]
                       ) AS tags,
                       s.source_type, s.source_filename,
                       s.word_count, s.char_count, s.reading_minutes,
                       s.prompt_tokens, s.reply_tokens, s.ai_model,
                       0.0::double precision AS relevance_score,
                       s.created_at, s.updated_at
                  FROM summaries s
                  JOIN lessons l ON l.id = s.lesson_id
                  JOIN disciplines d ON d.id = l.discipline_id
                 WHERE s.id = :id
                """;
        return jdbc.sql(sql).param("id", id).query(this::mapSummary).optional();
    }

    public Optional<SummaryResponse> findSummaryByLessonId(UUID lessonId) {
        return findSummaryIdByLessonId(lessonId).flatMap(this::findSummaryById);
    }

    /**
     * Busca Full-Text completa (titulo, tags e conteudo) com filtros por disciplina, aula e tags,
     * alem de ordenacao por data, relevancia (ts_rank_cd + trigram) e tamanho (char_count).
     */
    public PagedResponse<SummaryResponse> searchSummaries(SummarySearchFilter filter) {
        boolean hasQuery = filter.query() != null && !filter.query().isBlank();
        boolean hasTags = filter.tags() != null && !filter.tags().isEmpty();

        StringBuilder where = new StringBuilder(" WHERE 1=1 ");
        Map<String, Object> params = new LinkedHashMap<>();

        if (filter.disciplineId() != null) {
            where.append(" AND d.id = :disciplineId ");
            params.put("disciplineId", filter.disciplineId());
        }
        if (filter.lessonId() != null) {
            where.append(" AND l.id = :lessonId ");
            params.put("lessonId", filter.lessonId());
        }
        if (hasTags) {
            List<String> tagKeys = filter.tags().stream()
                    .map(TextMetrics::normalizeTagKey)
                    .filter(k -> !k.isBlank())
                    .distinct()
                    .toList();
            if (!tagKeys.isEmpty()) {
                where.append("""
                         AND (
                             SELECT COUNT(DISTINCT lower(immutable_unaccent(t.name)))
                               FROM summary_tags st
                               JOIN tags t ON t.id = st.tag_id
                              WHERE st.summary_id = s.id
                                AND lower(immutable_unaccent(t.name)) IN (:tagKeys)
                         ) = :tagCount
                        """);
                params.put("tagKeys", tagKeys);
                params.put("tagCount", tagKeys.size());
            }
        }
        if (hasQuery) {
            params.put("q", filter.query().trim());
            where.append("""
                     AND (
                         s.search_vector @@ websearch_to_tsquery('pt_unaccent', :q)
                         OR s.search_vector @@ websearch_to_tsquery('portuguese', :q)
                         OR immutable_unaccent(s.title) ILIKE '%' || immutable_unaccent(:q) || '%'
                         OR immutable_unaccent(s.content) ILIKE '%' || immutable_unaccent(:q) || '%'
                         OR word_similarity(lower(immutable_unaccent(:q)), lower(immutable_unaccent(s.title || ' ' || s.tags_text))) > 0.35
                     )
                    """);
        }

        String countSql = """
                SELECT COUNT(*)
                  FROM summaries s
                  JOIN lessons l ON l.id = s.lesson_id
                  JOIN disciplines d ON d.id = l.discipline_id
                """ + where;

        long totalItems = applyParams(jdbc.sql(countSql), params).query(Long.class).single();

        String relevanceExpr = hasQuery
                ? """
                  (
                      GREATEST(
                          COALESCE(ts_rank_cd(s.search_vector, websearch_to_tsquery('pt_unaccent', :q)), 0),
                          COALESCE(ts_rank_cd(s.search_vector, websearch_to_tsquery('portuguese', :q)), 0)
                      ) * 2.0
                      + COALESCE(word_similarity(lower(immutable_unaccent(:q)), lower(immutable_unaccent(s.title || ' ' || s.tags_text))), 0)
                      + CASE WHEN immutable_unaccent(s.title) ILIKE '%' || immutable_unaccent(:q) || '%' THEN 0.5 ELSE 0 END
                  )::double precision
                  """
                : "0.0::double precision";

        String snippetExpr = hasQuery
                ? """
                  ts_headline(
                      'pt_unaccent',
                      regexp_replace(s.content, '[#*`>_\\-]+', ' ', 'g'),
                      websearch_to_tsquery('pt_unaccent', :q),
                      'StartSel=<mark>, StopSel=</mark>, MaxWords=34, MinWords=14, MaxFragments=1'
                  )
                  """
                : "LEFT(regexp_replace(s.content, '[#*`>_\\-]+', ' ', 'g'), 220)";

        String direction = "asc".equalsIgnoreCase(filter.sortDir()) ? "ASC" : "DESC";
        String sortBy = filter.sortBy() == null ? "date" : filter.sortBy().toLowerCase(Locale.ROOT);
        String orderBy = switch (sortBy) {
            case "relevance" -> hasQuery
                    ? " ORDER BY relevance_score " + direction + ", s.updated_at DESC "
                    : " ORDER BY s.updated_at " + direction + " ";
            case "size" -> " ORDER BY s.char_count " + direction + ", s.updated_at DESC ";
            default -> " ORDER BY s.updated_at " + direction + " ";
        };

        int page = Math.max(0, filter.page());
        int size = Math.min(100, Math.max(1, filter.size()));
        params.put("limit", size);
        params.put("offset", page * size);

        String dataSql = """
                SELECT s.id, s.lesson_id, l.title AS lesson_title,
                       d.id AS discipline_id, d.name AS discipline_name, d.color_hex AS discipline_color_hex,
                       s.title, s.content,
                       """ + snippetExpr + """
                       AS snippet,
                       COALESCE(
                           (SELECT array_agg(t.name ORDER BY t.name)
                              FROM summary_tags st JOIN tags t ON t.id = st.tag_id
                             WHERE st.summary_id = s.id),
                           ARRAY[]::varchar[]
                       ) AS tags,
                       s.source_type, s.source_filename,
                       s.word_count, s.char_count, s.reading_minutes,
                       s.prompt_tokens, s.reply_tokens, s.ai_model,
                       """ + relevanceExpr + """
                       AS relevance_score,
                       s.created_at, s.updated_at
                  FROM summaries s
                  JOIN lessons l ON l.id = s.lesson_id
                  JOIN disciplines d ON d.id = l.discipline_id
                """ + where + orderBy + " LIMIT :limit OFFSET :offset ";

        List<SummaryResponse> items = applyParams(jdbc.sql(dataSql), params).query(this::mapSummary).list();
        int totalPages = (int) Math.ceil((double) totalItems / size);
        return new PagedResponse<>(items, totalItems, page, size, totalPages);
    }

    public List<TagStatResponse> findAllTagsWithStats() {
        String sql = """
                SELECT t.id, t.name, COUNT(st.summary_id) AS summary_count
                  FROM tags t
                  JOIN summary_tags st ON st.tag_id = t.id
                 GROUP BY t.id, t.name
                 ORDER BY summary_count DESC, t.name ASC
                """;
        return jdbc.sql(sql)
                .query((rs, rowNum) -> new TagStatResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("name"),
                        rs.getInt("summary_count")
                ))
                .list();
    }

    private JdbcClient.StatementSpec applyParams(JdbcClient.StatementSpec spec, Map<String, Object> params) {
        JdbcClient.StatementSpec current = spec;
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            current = current.param(entry.getKey(), entry.getValue());
        }
        return current;
    }

    private DisciplineResponse mapDiscipline(ResultSet rs, int rowNum) throws SQLException {
        return new DisciplineResponse(
                rs.getObject("id", UUID.class),
                rs.getString("name"),
                rs.getString("description"),
                rs.getString("color_hex"),
                rs.getInt("lesson_count"),
                rs.getInt("summary_count"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private LessonResponse mapLesson(ResultSet rs, int rowNum) throws SQLException {
        UUID summaryId = rs.getObject("summary_id", UUID.class);
        Date sqlDate = rs.getDate("lesson_date");
        return new LessonResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("discipline_id", UUID.class),
                rs.getString("discipline_name"),
                rs.getString("discipline_color_hex"),
                rs.getString("title"),
                rs.getInt("lesson_order"),
                sqlDate != null ? sqlDate.toLocalDate() : null,
                summaryId != null,
                summaryId,
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private SummaryResponse mapSummary(ResultSet rs, int rowNum) throws SQLException {
        Array tagsArray = rs.getArray("tags");
        List<String> tags = List.of();
        if (tagsArray != null) {
            Object raw = tagsArray.getArray();
            if (raw instanceof String[] arr) {
                tags = Arrays.asList(arr);
            }
        }
        Integer promptTokens = rs.getObject("prompt_tokens") != null ? rs.getInt("prompt_tokens") : null;
        Integer replyTokens = rs.getObject("reply_tokens") != null ? rs.getInt("reply_tokens") : null;
        double score = rs.getDouble("relevance_score");

        return new SummaryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("lesson_id", UUID.class),
                rs.getString("lesson_title"),
                rs.getObject("discipline_id", UUID.class),
                rs.getString("discipline_name"),
                rs.getString("discipline_color_hex"),
                rs.getString("title"),
                rs.getString("content"),
                rs.getString("snippet"),
                tags,
                rs.getString("source_type"),
                rs.getString("source_filename"),
                rs.getInt("word_count"),
                rs.getInt("char_count"),
                rs.getInt("reading_minutes"),
                promptTokens,
                replyTokens,
                rs.getString("ai_model"),
                score > 0 ? Math.round(score * 1000.0) / 1000.0 : null,
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at"))
        );
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
