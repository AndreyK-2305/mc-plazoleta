package com.pragma.plazoleta.application.dto.request;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
@AllArgsConstructor
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE, requiredProperties = {"restaurantId", "items"})
public class OrderRequestDto {

    @NotNull(message = "Restaurant ID is required")
    @Positive(message = "Restaurant ID must be positive")
    @JsonDeserialize(using = OrderNumberDeserializers.LongValue.class)
    @Schema(implementation = Long.class, minimum = "1", example = "1")
    private Long restaurantId;

    @NotEmpty(message = "Order must contain at least one item")
    @Valid
    @JsonFormat(without = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    @ArraySchema(minItems = 1, schema = @Schema(implementation = OrderItemRequestDto.class))
    private List<@NotNull(message = "Order item must not be null") OrderItemRequestDto> items;

    @JsonAnySetter
    public void rejectUnknownProperty(String name, JsonNode value) {
        throw new IllegalArgumentException("Unexpected order property: " + name);
    }
}
