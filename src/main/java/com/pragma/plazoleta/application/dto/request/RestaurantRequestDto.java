package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.pragma.plazoleta.application.constants.ValidationConstants;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class RestaurantRequestDto {

    @Schema(example = "Restaurant 24", maxLength = ValidationConstants.MAX_TEXT_LENGTH)
    @NotBlank(message = ApplicationErrorMessages.RESTAURANT_NAME_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_TEXT_LENGTH, message = ApplicationErrorMessages.RESTAURANT_NAME_MUST_NOT_EXCEED_255_CHARACTERS)
    private String name;

    @Schema(example = "000900123456", maxLength = ValidationConstants.MAX_TEXT_LENGTH)
    @NotBlank(message = ApplicationErrorMessages.NIT_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_TEXT_LENGTH, message = ApplicationErrorMessages.NIT_MUST_NOT_EXCEED_255_DIGITS)
    @Pattern(
            regexp = ValidationConstants.DIGITS_PATTERN,
            message = ApplicationErrorMessages.NIT_MUST_CONTAIN_ONLY_DIGITS
    )
    private String nit;

    @Schema(example = "Main Street 123", maxLength = ValidationConstants.MAX_TEXT_LENGTH)
    @NotBlank(message = ApplicationErrorMessages.ADDRESS_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_TEXT_LENGTH, message = ApplicationErrorMessages.ADDRESS_MUST_NOT_EXCEED_255_CHARACTERS)
    private String address;

    @Schema(example = "+573000000000", maxLength = ValidationConstants.MAX_PHONE_NUMBER_LENGTH)
    @NotBlank(message = ApplicationErrorMessages.PHONE_NUMBER_IS_REQUIRED)
    @Size(
            max = ValidationConstants.MAX_PHONE_NUMBER_LENGTH,
            message = ApplicationErrorMessages.PHONE_NUMBER_MUST_NOT_EXCEED_13_CHARACTERS
    )
    @Pattern(
            regexp = ValidationConstants.PHONE_NUMBER_PATTERN,
            message = ApplicationErrorMessages.INVALID_PHONE_NUMBER_FORMAT
    )
    private String phoneNumber;

    @Schema(example = "https://example.com/logo.png", maxLength = ValidationConstants.MAX_URL_LENGTH)
    @NotBlank(message = ApplicationErrorMessages.LOGO_URL_IS_REQUIRED)
    @Size(max = ValidationConstants.MAX_URL_LENGTH, message = ApplicationErrorMessages.LOGO_URL_MUST_NOT_EXCEED_2048_CHARACTERS)
    private String logoUrl;

    @Schema(example = "1", description = "ID of the restaurant owner in the users service")
    @NotNull(message = ApplicationErrorMessages.OWNER_ID_IS_REQUIRED)
    private Long ownerId;
}
