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
import static org.junit.jupiter.api.Assertions.assertTrue;

class DishRequestDtoTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void openValidatorFactory() {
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
    void shouldAcceptValidRequest() {
        DishRequestDto request = new DishRequestDto("Hamburger", 15000, "Classic hamburger",
                "https://example.com/hamburger.png", 1L, 2L);

        assertTrue(validator.validate(request).isEmpty());
    }

    @ParameterizedTest
    @CsvSource({
            "name, Dish name is required",
            "price, Price is required",
            "description, Description is required",
            "imageUrl, Image URL is required",
            "restaurantId, Restaurant ID is required",
            "categoryId, Category ID is required"
    })
    void shouldRejectMissingField(String field, String message) {
        assertViolation(field, null, message);
    }

    @ParameterizedTest
    @CsvSource({
            "name, Dish name is required",
            "description, Description is required",
            "imageUrl, Image URL is required"
    })
    void shouldRejectBlankText(String field, String message) {
        assertViolation(field, "", message);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void shouldRejectNonPositivePrice(int price) {
        assertViolation("price", price, "Price must be greater than zero");
    }

    @ParameterizedTest
    @CsvSource({
            "name, 255, Dish name must not exceed 255 characters",
            "description, 1000, Description must not exceed 1000 characters",
            "imageUrl, 2048, Image URL must not exceed 2048 characters"
    })
    void shouldValidateTextLengthBoundary(String field, int maximumLength, String message) {
        assertTrue(validator.validateValue(DishRequestDto.class, field, "a".repeat(maximumLength)).isEmpty());
        assertViolation(field, "a".repeat(maximumLength + 1), message);
    }

    private void assertViolation(String field, Object value, String message) {
        Set<ConstraintViolation<DishRequestDto>> violations =
                validator.validateValue(DishRequestDto.class, field, value);
        assertEquals(1, violations.size());
        ConstraintViolation<DishRequestDto> violation = violations.iterator().next();
        assertEquals(field, violation.getPropertyPath().toString());
        assertEquals(message, violation.getMessage());
    }
}
