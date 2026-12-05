package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

public final class OrderNumberDeserializers {

    private OrderNumberDeserializers() {
    }

    public static class LongValue extends JsonDeserializer<Long> {

        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Long.class, ApplicationErrorMessages.EXPECTED_A_JSON_INTEGER);
            }
            return parser.getLongValue();
        }
    }

    public static class IntegerValue extends JsonDeserializer<Integer> {

        @Override
        public Integer deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (!parser.hasToken(JsonToken.VALUE_NUMBER_INT)) {
                return context.reportInputMismatch(Integer.class, ApplicationErrorMessages.EXPECTED_A_JSON_INTEGER);
            }
            return parser.getIntValue();
        }
    }
}
