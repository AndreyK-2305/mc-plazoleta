package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.pragma.plazoleta.application.constants.ValidationConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;

public record DeliverOrderRequestDto(

        @NotBlank(message = ApplicationErrorMessages.DELIVERY_PIN_IS_REQUIRED)
        @Pattern(
                regexp = ValidationConstants.PIN_PATTERN,
                message = ApplicationErrorMessages.DELIVERY_PIN_MUST_CONTAIN_SIX_DIGITS
        )
        @Schema(
                example = "038192",
                minLength = 6,
                maxLength = ValidationConstants.PIN_LENGTH
        )
        @JsonDeserialize(using = DeliveryPinDeserializer.class)
        String pin

) {

    @Override
    public String toString() {
        return "DeliverOrderRequestDto[REDACTED]";
    }
}