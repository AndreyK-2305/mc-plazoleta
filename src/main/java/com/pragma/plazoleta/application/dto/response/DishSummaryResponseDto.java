package com.pragma.plazoleta.application.dto.response;

public record DishSummaryResponseDto(
        Long id,
        String name,
        Integer price,
        String description,
        String imageUrl,
        Long categoryId
) {
}