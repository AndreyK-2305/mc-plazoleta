package com.pragma.plazoleta.infrastructure.out.feign.dto;

public record CustomerContactResponseDto(
        Long customerId,
        String phoneNumber
) {
}