package com.pragma.plazoleta.application.dto.request;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

import java.io.IOException;

public class DeliveryPinDeserializer
        extends JsonDeserializer<String> {

    @Override
    public String deserialize(
            JsonParser parser,
            DeserializationContext context
    ) throws IOException {

        if (!parser.hasToken(JsonToken.VALUE_STRING)) {
            return context.reportInputMismatch(
                    String.class,
                    "Delivery PIN must be a JSON string"
            );
        }

        return parser.getText();
    }
}