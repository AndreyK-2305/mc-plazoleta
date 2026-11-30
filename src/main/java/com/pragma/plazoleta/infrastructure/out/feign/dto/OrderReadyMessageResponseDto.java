package com.pragma.plazoleta.infrastructure.out.feign.dto;

public record OrderReadyMessageResponseDto(

        String messageSid,

        String status

) {
}