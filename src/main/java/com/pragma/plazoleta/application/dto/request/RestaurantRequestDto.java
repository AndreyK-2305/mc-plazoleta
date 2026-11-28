package com.pragma.plazoleta.application.dto.request;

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

    @NotBlank(message = "Restaurant name is required")
    private String name;

    @NotBlank(message = "NIT is required")
    @Pattern(
            regexp = "^\\d+$",
            message = "NIT must contain only digits"
    )
    private String nit;

    @NotBlank(message = "Address is required")
    private String address;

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

    @NotBlank(message = "Logo URL is required")
    private String logoUrl;

    @NotNull(message = "Owner ID is required")
    private Long ownerId;
}
