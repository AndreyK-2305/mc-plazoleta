package com.pragma.plazoleta.application.dto.request;

import com.pragma.plazoleta.application.constants.ApplicationErrorMessages;
import com.pragma.plazoleta.application.constants.ValidationConstants;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.pragma.plazoleta.application.validation.BcryptPasswordLength;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record EmployeeRequestDto(
        @NotBlank @Size(max = ValidationConstants.MAX_TEXT_LENGTH) String name,
        @NotBlank @Size(max = ValidationConstants.MAX_TEXT_LENGTH) String lastName,
        @NotBlank @Size(max = ValidationConstants.MAX_TEXT_LENGTH) @Pattern(regexp = ValidationConstants.DIGITS_PATTERN) String documentNumber,
        @NotBlank @Size(max = ValidationConstants.MAX_PHONE_NUMBER_LENGTH) @Pattern(regexp = ValidationConstants.PHONE_NUMBER_PATTERN) String phoneNumber,
        @NotBlank @Email @Size(max = ValidationConstants.MAX_TEXT_LENGTH) String email,
        @NotNull @Positive @Schema(description = "Current role ID for EMPLOYEE") Long roleId,
        @NotBlank @BcryptPasswordLength
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password
) {

    @JsonSetter("ownerId")
    @Schema(hidden = true)
    public void rejectOwnerId(Object ignored) {
        throw new IllegalArgumentException(ApplicationErrorMessages.OWNER_ID_MUST_COME_FROM_THE_AUTHENTICATED_TOKEN);
    }

    @Override
    public String toString() {
        return "EmployeeRequestDto[redacted]";
    }
}
