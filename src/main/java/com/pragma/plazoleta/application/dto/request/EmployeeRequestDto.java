package com.pragma.plazoleta.application.dto.request;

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
        @NotBlank @Size(max = 255) String name,
        @NotBlank @Size(max = 255) String lastName,
        @NotBlank @Size(max = 255) @Pattern(regexp = "^\\d+$") String documentNumber,
        @NotBlank @Size(max = 13) @Pattern(regexp = "^\\+?\\d+$") String phoneNumber,
        @NotBlank @Email @Size(max = 255) String email,
        @NotNull @Positive @Schema(description = "Current role ID for EMPLOYEE") Long roleId,
        @NotBlank @BcryptPasswordLength
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) String password
) {

    @JsonSetter("ownerId")
    @Schema(hidden = true)
    public void rejectOwnerId(Object ignored) {
        throw new IllegalArgumentException("Owner ID must come from the authenticated token");
    }

    @Override
    public String toString() {
        return "EmployeeRequestDto[redacted]";
    }
}
