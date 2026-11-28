package com.pragma.plazoleta.application.dto.request;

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

    @Schema(example = "Restaurant 24", maxLength = 255)
    @NotBlank(message = "Restaurant name is required")
    @Size(max = 255, message = "Restaurant name must not exceed 255 characters")
    private String name;

    @Schema(example = "000900123456", maxLength = 255)
    @NotBlank(message = "NIT is required")
    @Size(max = 255, message = "NIT must not exceed 255 digits")
    @Pattern(
            regexp = "^\\d+$",
            message = "NIT must contain only digits"
    )
    private String nit;

    @Schema(example = "Main Street 123", maxLength = 255)
    @NotBlank(message = "Address is required")
    @Size(max = 255, message = "Address must not exceed 255 characters")
    private String address;

    @Schema(example = "+573000000000", maxLength = 13)
    @NotBlank(message = "Phone number is required")
    @Size(
            max = 13,
            message = "Phone number must not exceed 13 characters"
    )
    @Pattern(
            regexp = "^\\+?\\d+$",
            message = "Invalid phone number format"
    )
    private String phoneNumber;

    @Schema(example = "https://example.com/logo.png", maxLength = 2048)
    @NotBlank(message = "Logo URL is required")
    @Size(max = 2048, message = "Logo URL must not exceed 2048 characters")
    private String logoUrl;

    @Schema(example = "1", description = "ID of the restaurant owner in the users service")
    @NotNull(message = "Owner ID is required")
    private Long ownerId;
}
