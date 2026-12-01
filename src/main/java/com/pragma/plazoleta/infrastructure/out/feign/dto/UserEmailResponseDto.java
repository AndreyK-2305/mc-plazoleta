package com.pragma.plazoleta.infrastructure.out.feign.dto;

public record UserEmailResponseDto(
        Long userId,
        String email
) {
}