package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {"dishId", "quantity"})
public class OrderItemRequestDto {

    @NotNull(message = ApplicationErrorMessages.DISH_ID_IS_REQUIRED)
    @Positive(message = ApplicationErrorMessages.DISH_ID_MUST_BE_POSITIVE)
    @JsonDeserialize(using = OrderNumberDeserializers.LongValue.class)
    @Schema(implementation = Long.class, minimum = "1", example = "5")
    private Long dishId;

    @NotNull(message = ApplicationErrorMessages.QUANTITY_IS_REQUIRED)
    @Positive(message = ApplicationErrorMessages.QUANTITY_MUST_BE_POSITIVE)
    @JsonDeserialize(using = OrderNumberDeserializers.IntegerValue.class)
    @Schema(implementation = Integer.class, minimum = "1", example = "2")
    private Integer quantity;

    @JsonAnySetter
    public void rejectUnknownProperty(String name, JsonNode value) {
        throw new IllegalArgumentException(ApplicationErrorMessages.UNEXPECTED_ORDER_ITEM_PROPERTY + name);
    }
}
