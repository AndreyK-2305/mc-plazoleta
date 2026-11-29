package com.pragma.plazoleta.application.dto.response;

import java.util.List;

public record PaginatedResponseDto<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
}
