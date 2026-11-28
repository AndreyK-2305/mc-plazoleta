package com.pragma.plazoleta.application.dto.request;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RestaurantRequestDtoTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void initializeValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @Test
    void shouldAcceptValidRestaurantRequest() {
        RestaurantRequestDto request = new RestaurantRequestDto(
                "Central 24", "123456789", "100 Main Street", "3001234567",
                "https://example.com/logo.png", 42L);

        assertTrue(validator.validate(request).isEmpty());
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "name, '', Restaurant name is required",
            "nit, '', NIT is required",
            "nit, 123ABC, NIT must contain only digits",
            "nit, 123-456, NIT must contain only digits",
            "address, '', Address is required",
            "phoneNumber, '', Phone number is required",
            "phoneNumber, 123ABC, Invalid phone number format",
            "phoneNumber, 57300+1234567, Invalid phone number format",
            "phoneNumber, +5730012345678, Phone number must not exceed 13 characters",
            "logoUrl, '', Logo URL is required",
            "ownerId, NULL, Owner ID is required"
    })
    void shouldReportViolationOnInvalidField(String field, String value, String message) {
        Set<ConstraintViolation<RestaurantRequestDto>> violations =
                validator.validateValue(RestaurantRequestDto.class, field, value);

        assertFalse(violations.isEmpty());
        violations.forEach(violation -> assertEquals(field, violation.getPropertyPath().toString()));
        assertTrue(violations.stream().anyMatch(violation -> message.equals(violation.getMessage())));
    }

    @ParameterizedTest
    @CsvSource({
            "name, '', A, 255, Restaurant name must not exceed 255 characters",
            "nit, '', 0, 255, NIT must not exceed 255 digits",
            "address, '', A, 255, Address must not exceed 255 characters",
            "logoUrl, https://example.com/, a, 2048, Logo URL must not exceed 2048 characters",
            "phoneNumber, +, 0, 13, Phone number must not exceed 13 characters"
    })
    void shouldValidateLengthBoundary(String field, String prefix, String filler, int maximumLength, String message) {
        String maximumValue = prefix + filler.repeat(maximumLength - prefix.length());

        assertTrue(validator.validateValue(RestaurantRequestDto.class, field, maximumValue).isEmpty());

        Set<ConstraintViolation<RestaurantRequestDto>> violations =
                validator.validateValue(RestaurantRequestDto.class, field, maximumValue + filler);
        assertEquals(1, violations.size());
        ConstraintViolation<RestaurantRequestDto> violation = violations.iterator().next();
        assertEquals(field, violation.getPropertyPath().toString());
        assertEquals(message, violation.getMessage());
    }

    @Test
    void shouldAcceptNitWithLeadingZeros() {
        assertTrue(validator.validateValue(RestaurantRequestDto.class, "nit", "001234567").isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"03001234567", "+3001234567", "+573001234567"})
    void shouldAcceptValidPhoneNumber(String phoneNumber) {
        assertTrue(validator.validateValue(RestaurantRequestDto.class, "phoneNumber", phoneNumber).isEmpty());
    }
}
