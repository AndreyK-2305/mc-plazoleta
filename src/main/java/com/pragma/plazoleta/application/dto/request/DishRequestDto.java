package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.pragma.plazoleta.application.constants.ValidationConstants;
import com.fasterxml.jackson.databind.annotation.JsonDeserialize;
import jakarta.validation.constraints.*;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class DishRequestDto {

    @NotBlank(message = ApplicationErrorMessages.DISH_NAME_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_TEXT_LENGTH, message = ApplicationErrorMessages.DISH_NAME_MUST_NOT_EXCEED_255_CHARACTERS)
    private String name;

    @NotNull(message = ApplicationErrorMessages.PRICE_IS_REQUIRED)
    @Positive(message = ApplicationErrorMessages.PRICE_MUST_BE_GREATER_THAN_ZERO)
    @JsonDeserialize(using = DishPriceDeserializer.class)
    private Integer price;

    @NotBlank(message = ApplicationErrorMessages.DESCRIPTION_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_DESCRIPTION_LENGTH, message = ApplicationErrorMessages.DESCRIPTION_MUST_NOT_EXCEED_1000_CHARACTERS)
    private String description;

    @NotBlank(message = ApplicationErrorMessages.IMAGE_URL_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_URL_LENGTH, message = ApplicationErrorMessages.IMAGE_URL_MUST_NOT_EXCEED_2048_CHARACTERS)
    private String imageUrl;

    @NotNull(message = ApplicationErrorMessages.RESTAURANT_ID_IS_REQUIRED)
    private Long restaurantId;

    @NotNull(message = ApplicationErrorMessages.CATEGORY_ID_IS_REQUIRED)
    private Long categoryId;
}
