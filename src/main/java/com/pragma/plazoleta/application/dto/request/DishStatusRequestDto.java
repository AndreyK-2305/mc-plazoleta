package com.pragma.plazoleta.application.dto.request;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;

import java.io.IOException;

@Getter
@JsonDeserialize(using = DishStatusRequestDto.Deserializer.class)
@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public class DishStatusRequestDto {

    @NotNull(message = "Active status is required")
    @Schema(implementation = Boolean.class, requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean active;

    public static class Deserializer extends JsonDeserializer<DishStatusRequestDto> {

        @Override
        public DishStatusRequestDto deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedStartObjectToken()) {
                return context.reportInputMismatch(DishStatusRequestDto.class, "Expected a dish status object");
            }

            DishStatusRequestDto request = new DishStatusRequestDto();
            JsonToken property = parser.nextToken();
            if (property == JsonToken.END_OBJECT) {
                return request;
            }
            if (property != JsonToken.FIELD_NAME || !"active".equals(parser.currentName())) {
                return context.reportInputMismatch(DishStatusRequestDto.class, "Only active may be supplied");
            }

            JsonToken value = parser.nextToken();
            if (value != JsonToken.VALUE_TRUE && value != JsonToken.VALUE_FALSE) {
                return context.reportInputMismatch(DishStatusRequestDto.class, "Active status must be a JSON boolean");
            }
            if (parser.nextToken() != JsonToken.END_OBJECT) {
                return context.reportInputMismatch(DishStatusRequestDto.class, "Only active may be supplied");
            }

            request.active = value == JsonToken.VALUE_TRUE;
            return request;
        }
    }
}
