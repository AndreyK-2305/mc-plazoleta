package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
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

    @NotNull(message = ApplicationErrorMessages.ACTIVE_STATUS_IS_REQUIRED)
    @Schema(implementation = Boolean.class, requiredMode = Schema.RequiredMode.REQUIRED)
    private Boolean active;

    public static class Deserializer extends JsonDeserializer<DishStatusRequestDto> {

        @Override
        public DishStatusRequestDto deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.isExpectedStartObjectToken()) {
                return context.reportInputMismatch(DishStatusRequestDto.class, ApplicationErrorMessages.EXPECTED_A_DISH_STATUS_OBJECT);
            }

            DishStatusRequestDto request = new DishStatusRequestDto();
            JsonToken property = parser.nextToken();
            if (property == JsonToken.END_OBJECT) {
                return request;
            }
            if (property != JsonToken.FIELD_NAME || !"active".equals(parser.currentName())) {
                return context.reportInputMismatch(DishStatusRequestDto.class, ApplicationErrorMessages.ONLY_ACTIVE_MAY_BE_SUPPLIED);
            }

            JsonToken value = parser.nextToken();
            if (value != JsonToken.VALUE_TRUE && value != JsonToken.VALUE_FALSE) {
                return context.reportInputMismatch(DishStatusRequestDto.class, ApplicationErrorMessages.ACTIVE_STATUS_MUST_BE_A_JSON_BOOLEAN);
            }
            if (parser.nextToken() != JsonToken.END_OBJECT) {
                return context.reportInputMismatch(DishStatusRequestDto.class, ApplicationErrorMessages.ONLY_ACTIVE_MAY_BE_SUPPLIED);
            }

            request.active = value == JsonToken.VALUE_TRUE;
            return request;
        }
    }
}
