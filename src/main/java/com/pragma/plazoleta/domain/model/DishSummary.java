package com.pragma.plazoleta.domain.model;

public record DishSummary(
        Long id,
        String name,
        Integer price,
        String description,
        String imageUrl,
        Long categoryId
    ) {
}
