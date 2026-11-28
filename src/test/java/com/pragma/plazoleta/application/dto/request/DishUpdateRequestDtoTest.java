package com.pragma.plazoleta.application.dto.request;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DishUpdateRequestDtoTest {

    private final ObjectMapper mapper = new ObjectMapper();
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
    void shouldLeaveOmittedFieldsUnset() throws Exception {
        DishUpdateRequestDto priceOnly = read("{\"price\":2147483647}");
        DishUpdateRequestDto descriptionOnly = read("{\"description\":\"New description\"}");

        assertEquals(Integer.MAX_VALUE, priceOnly.getPrice());
        assertNull(priceOnly.getDescription());
        assertNull(descriptionOnly.getPrice());
        assertEquals("New description", descriptionOnly.getDescription());
        assertTrue(validator.validate(priceOnly).isEmpty());
        assertTrue(validator.validate(descriptionOnly).isEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"price\":null}",
            "{\"description\":null}",
            "{\"price\":12.5}",
            "{\"price\":\"12\"}",
            "{\"price\":2147483648}",
            "{\"description\":12}",
            "{\"description\":true}"
    })
    void shouldRejectExplicitNullAndInvalidJsonTypes(String json) {
        assertThrows(JsonProcessingException.class, () -> read(json));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, -1})
    void shouldRejectNonPositivePrice(int price) {
        assertViolation("price", price, "Price must be greater than zero");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " \t\n", "\u2003"})
    void shouldRejectBlankDescription(String description) {
        assertViolation("description", description, "Description must not be blank");
    }

    @Test
    void shouldValidateDescriptionLengthBoundary() {
        String maximum = "a".repeat(1000);
        assertTrue(validator.validateValue(DishUpdateRequestDto.class, "description", maximum).isEmpty());
        assertViolation("description", maximum + "a", "Description must not exceed 1000 characters");
    }

    private DishUpdateRequestDto read(String json) throws JsonProcessingException {
        return mapper.readValue(json, DishUpdateRequestDto.class);
    }

    private void assertViolation(String field, Object value, String message) {
        Set<ConstraintViolation<DishUpdateRequestDto>> violations =
                validator.validateValue(DishUpdateRequestDto.class, field, value);
        assertEquals(1, violations.size());
        ConstraintViolation<DishUpdateRequestDto> violation = violations.iterator().next();
        assertEquals(field, violation.getPropertyPath().toString());
        assertEquals(message, violation.getMessage());
    }
}
