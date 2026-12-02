package com.seniorlabs.studylab.study.dto;

import java.util.List;
import java.util.UUID;

public final class SearchDtos {

    private SearchDtos() {}

    public record SummarySearchFilter(
            String query,
            UUID disciplineId,
            UUID lessonId,
            List<String> tags,
            String sortBy,
            String sortDir,
            int page,
            int size
    ) {}

    public record PagedResponse<T>(
            List<T> items,
            long totalItems,
            int page,
            int size,
            int totalPages
    ) {}
}
