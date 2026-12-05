package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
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

    @NotNull(message = ApplicationErrorMessages.RESTAURANT_ID_IS_REQUIRED)
    @Positive(message = ApplicationErrorMessages.RESTAURANT_ID_MUST_BE_POSITIVE)
    @JsonDeserialize(using = OrderNumberDeserializers.LongValue.class)
    @Schema(implementation = Long.class, minimum = "1", example = "1")
    private Long restaurantId;

    @NotEmpty(message = ApplicationErrorMessages.ORDER_MUST_CONTAIN_AT_LEAST_ONE_ITEM)
    @Valid
    @JsonFormat(without = JsonFormat.Feature.ACCEPT_SINGLE_VALUE_AS_ARRAY)
    @ArraySchema(minItems = 1, schema = @Schema(implementation = OrderItemRequestDto.class))
    private List<@NotNull(message = ApplicationErrorMessages.ORDER_ITEM_MUST_NOT_BE_NULL) OrderItemRequestDto> items;

    @JsonAnySetter
    public void rejectUnknownProperty(String name, JsonNode value) {
        throw new IllegalArgumentException(ApplicationErrorMessages.UNEXPECTED_ORDER_PROPERTY + name);
    }
}
