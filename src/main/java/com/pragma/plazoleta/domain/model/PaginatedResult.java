package com.pragma.plazoleta.domain.model;

import java.util.List;

public record PaginatedResult<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public PaginatedResult {
        content = List.copyOf(content);
    }
}
