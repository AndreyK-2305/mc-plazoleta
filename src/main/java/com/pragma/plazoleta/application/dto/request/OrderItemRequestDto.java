package com.pragma.plazoleta.application.dto.request;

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

    @NotNull(message = "Dish ID is required")
    @Positive(message = "Dish ID must be positive")
    @JsonDeserialize(using = OrderNumberDeserializers.LongValue.class)
    @Schema(implementation = Long.class, minimum = "1", example = "5")
    private Long dishId;

    @NotNull(message = "Quantity is required")
    @Positive(message = "Quantity must be positive")
    @JsonDeserialize(using = OrderNumberDeserializers.IntegerValue.class)
    @Schema(implementation = Integer.class, minimum = "1", example = "2")
    private Integer quantity;

    @JsonAnySetter
    public void rejectUnknownProperty(String name, JsonNode value) {
        throw new IllegalArgumentException("Unexpected order item property: " + name);
    }
}
