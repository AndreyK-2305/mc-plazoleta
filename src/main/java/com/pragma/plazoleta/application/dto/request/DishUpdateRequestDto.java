package com.pragma.plazoleta.application.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.annotation.Nulls;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;

@Getter
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Include at least one of price and description. Omitted fields retain their values.")
public class DishUpdateRequestDto {

    @JsonSetter(nulls = Nulls.FAIL)
    @JsonDeserialize(using = DishPriceDeserializer.class)
    @Positive(message = "Price must be greater than zero")
    @Schema(description = "New positive 32-bit JSON integer price", example = "15000")
    private Integer price;

    @Pattern(regexp = "(?s).*[^\\p{javaWhitespace}].*", message = "Description must not be blank")
    @Size(max = 1000, message = "Description must not exceed 1000 characters")
    @Schema(type = "string", description = "New non-blank description", example = "Served with fries")
    private String description;

    @JsonSetter(value = "description", nulls = Nulls.FAIL)
    public void setDescription(JsonNode value) {
        if (!value.isTextual()) {
            throw new IllegalArgumentException("Description must be a JSON string");
        }
        description = value.textValue();
    }
}
