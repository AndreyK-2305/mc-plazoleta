package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.handler.IDishHandler;
import com.pragma.plazoleta.domain.exception.CategoryNotFoundException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.DomainException;
import com.pragma.plazoleta.domain.exception.InvalidDishPriceException;
import com.pragma.plazoleta.domain.exception.InvalidDishUpdateException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.infrastructure.configuration.JwtConfiguration;
import com.pragma.plazoleta.infrastructure.configuration.SecurityConfiguration;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(DishRestController.class)
@Import({SecurityConfiguration.class, JwtConfiguration.class})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class DishRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private IDishHandler handler;

    @Test
    void shouldCreateDishWithEmptyResponse() throws Exception {
        submit("15000")
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        verify(handler).createDish(argThat(request ->
                request.getPrice().equals(15000) && request.getRestaurantId().equals(31L)
                        && request.getCategoryId().equals(42L)), eq(11L));
    }

    @Test
    void shouldReportFieldValidationWithoutCallingHandler() throws Exception {
        mockMvc.perform(post("/dishes").header("Authorization", "Bearer " + TestJwt.token("OWNER", 11L)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.name").value("Dish name is required"))
                .andExpect(jsonPath("$.errors.price").value("Price is required"))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @ValueSource(strings = {"15000.9", "15000.0", "1e4", "\"15000\"", "2147483648", "true", "[]", "{}"})
    void shouldRejectNonIntegerOrOutOfRangeJsonPriceWithoutCallingHandler(String priceJson) throws Exception {
        submit(priceJson)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid dish request body"))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.cause").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());

        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @MethodSource("domainFailures")
    void shouldMapDomainFailuresToEnglishResponses(DomainException failure, int code, String message) throws Exception {
        doThrow(failure).when(handler).createDish(any(), eq(11L));

        submit("15000")
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.trace").doesNotExist())
                .andExpect(jsonPath("$.cause").doesNotExist())
                .andExpect(jsonPath("$.exception").doesNotExist());

        verify(handler).createDish(any(), eq(11L));
    }

    @Test
    void shouldPassPathIdAndPartialUpdateToHandler() throws Exception {
        patchDish("{\"description\":\"New description\"}")
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(handler).updateDish(eq(7L), argThat(request ->
                request.getPrice() == null && "New description".equals(request.getDescription())), eq(11L));
    }

    @Test
    void shouldRejectInvalidUpdateFieldWithoutCallingHandler() throws Exception {
        patchDish("{\"price\":0}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.price").value("Price must be greater than zero"));

        verifyNoInteractions(handler);
    }

    @Test
    void shouldUseLocalizedErrorForExplicitNull() throws Exception {
        patchDish("{\"description\":null}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid dish request body"))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @MethodSource("updateFailures")
    void shouldMapUpdateDomainFailures(DomainException failure, int code, String message) throws Exception {
        doThrow(failure).when(handler).updateDish(eq(7L), any(), eq(11L));

        patchDish("{\"price\":20000}")
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.trace").doesNotExist());

        verify(handler).updateDish(eq(7L), any(), eq(11L));
    }

    static Stream<Arguments> updateFailures() {
        return Stream.of(
                Arguments.of(new DishNotFoundException(), 404, "Dish not found"),
                Arguments.of(new InvalidDishUpdateException("Invalid update"), 400, "Invalid update"),
                Arguments.of(new InvalidDishPriceException(), 400, "Invalid Price")
        );
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldPassExactStatusAndAuthenticatedOwnerToHandler(boolean active) throws Exception {
        patchStatus("{\"active\":" + active + "}")
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        verify(handler).updateDishStatus(7L, active, 11L);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}",
            "{\"active\":null}",
            "{\"active\":\"true\"}",
            "{\"active\":\"false\"}",
            "{\"active\":0}",
            "{\"active\":1}",
            "{\"active\":1.5}",
            "{\"active\":{}}",
            "{\"active\":[]}",
            "{\"active\":true,\"active\":false}",
            "{\"active\":true,\"ownerId\":11}",
            "{\"active\":false,\"restaurantId\":31}",
            "{\"active\":false,\"price\":18000}",
            "{\"active\":true,\"description\":\"Other\"}",
            "{\"name\":\"Other\"}",
            "[]"
    })
    void shouldRejectAnythingOtherThanOneBooleanActiveField(String body) throws Exception {
        patchStatus(body).andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    private ResultActions patchStatus(String json) throws Exception {
        return mockMvc.perform(patch("/dishes/{id}/status", 7L)
                .header("Authorization", "Bearer " + TestJwt.token("OWNER", 11L))
                .contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions patchDish(String json) throws Exception {
        return mockMvc.perform(patch("/dishes/{id}", 7L).header("Authorization", "Bearer " + TestJwt.token("OWNER", 11L)).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    static Stream<Arguments> domainFailures() {
        return Stream.of(
                Arguments.of(new InvalidDishPriceException(), 400, "Invalid Price"),
                Arguments.of(new RestaurantNotFoundException(), 404, "Restaurant not found"),
                Arguments.of(new CategoryNotFoundException(), 404, "Category not found")
        );
    }

    private ResultActions submit(String priceJson) throws Exception {
        return mockMvc.perform(post("/dishes").header("Authorization", "Bearer " + TestJwt.token("OWNER", 11L)).contentType(MediaType.APPLICATION_JSON).content("""
                {
                    "name": "Hamburger",
                    "price": %s,
                    "description": "Classic hamburger",
                    "imageUrl": "https://example.com/hamburger.png",
                    "restaurantId": 31,
                    "categoryId": 42
                }
                """.formatted(priceJson)));
    }
}
