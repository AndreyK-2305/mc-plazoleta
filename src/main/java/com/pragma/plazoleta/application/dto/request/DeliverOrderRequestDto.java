package com.pragma.plazoleta.application.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

public record DeliverOrderRequestDto(

        @NotBlank(message = "Delivery PIN is required")
        @Pattern(
                regexp = "\\d{6}",
                message = "Delivery PIN must contain six digits"
        )
        @Schema(
                example = "038192",
                minLength = 6,
                maxLength = 6
        )
        @JsonDeserialize(using = DeliveryPinDeserializer.class)
        String pin

) {

    @Override
    public String toString() {
        return "DeliverOrderRequestDto[REDACTED]";
    }
}