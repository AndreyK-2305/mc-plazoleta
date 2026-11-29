package com.pragma.plazoleta.infrastructure.input.rest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantSummaryResponseDto;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.application.handler.IRestaurantHandler;
import com.pragma.plazoleta.domain.exception.InvalidOwnerRoleException;
import com.pragma.plazoleta.domain.exception.InvalidRestaurantNameException;
import com.pragma.plazoleta.domain.exception.OwnerNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceUnavailableException;
import com.pragma.plazoleta.infrastructure.configuration.JwtConfiguration;
import com.pragma.plazoleta.infrastructure.configuration.SecurityConfiguration;
import com.pragma.plazoleta.application.handler.IDishHandler;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.net.ConnectException;
import java.util.List;
import java.util.stream.Stream;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RestaurantRestController.class)
@Import({SecurityConfiguration.class, JwtConfiguration.class})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class RestaurantRestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private IRestaurantHandler handler;

    @MockitoBean
    private IDishHandler dishHandler;

    @Test
    void shouldCreateRestaurantWithEmptyResponse() throws Exception {
        submit(validRequest())
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        verify(handler).createRestaurant(argThat(request ->
                "001234567".equals(request.getNit()) && Long.valueOf(42).equals(request.getOwnerId())));
    }

    @Test
    void shouldRejectInvalidFieldsWithoutCallingHandler() throws Exception {
        RestaurantRequestDto request = validRequest();
        request.setName("");
        request.setNit("abc");
        request.setPhoneNumber("57300+1234567");
        request.setOwnerId(null);

        submit(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors.name").value("Restaurant name is required"))
                .andExpect(jsonPath("$.errors.nit").value("NIT must contain only digits"))
                .andExpect(jsonPath("$.errors.phoneNumber").value("Invalid phone number format"))
                .andExpect(jsonPath("$.errors.ownerId").value("Owner ID is required"));

        verifyNoInteractions(handler);
    }

    @Test
    void shouldRejectOversizedNitWithoutCallingHandler() throws Exception {
        RestaurantRequestDto request = validRequest();
        request.setNit("9".repeat(256));

        submit(request)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.nit").value("NIT must not exceed 255 digits"));

        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @MethodSource("creationFailures")
    void shouldReturnExpectedError(RuntimeException failure, int code, String message) throws Exception {
        doThrow(failure).when(handler).createRestaurant(any());

        submit(validRequest())
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.cause").doesNotExist());

        verify(handler).createRestaurant(any());
    }

    static Stream<Arguments> creationFailures() {
        return Stream.of(
                Arguments.of(new InvalidRestaurantNameException(), 400, "Restaurant name must not contain only digits"),
                Arguments.of(new InvalidOwnerRoleException(), 400, "User must have the OWNER role"),
                Arguments.of(new OwnerNotFoundException(), 404, "Restaurant owner not found"),
                Arguments.of(new RestaurantAlreadyExistsException(), 409, "A restaurant with this NIT already exists"),
                Arguments.of(new UserServiceResponseException("Unexpected upstream body"), 502,
                        "Invalid response from users service"),
                Arguments.of(new UserServiceUnavailableException(new ConnectException("Connection refused")), 503,
                        "Users service is unavailable")
        );
    }

    @Test
    void shouldUsePaginationDefaultsAndReturnOnlyPublicRestaurantFields() throws Exception {
        when(handler.listRestaurants(0, 10)).thenReturn(new PaginatedResponseDto<>(
                List.of(new RestaurantSummaryResponseDto(1L, "Arepas", "https://example.com/logo.png")),
                0, 10, 1, 1));

        mockMvc.perform(get("/restaurants").header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 1L)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "content": [{"id": 1, "name": "Arepas", "logoUrl": "https://example.com/logo.png"}],
                          "page": 0, "size": 10, "totalElements": 1, "totalPages": 1
                        }
                        """, org.springframework.test.json.JsonCompareMode.STRICT));

        verify(handler).listRestaurants(0, 10);
    }

    @ParameterizedTest
    @CsvSource({"page, abc", "size, abc", "page, 2147483648"})
    void shouldRejectNonNumericOrOutOfRangeIntegerParameters(String param, String value) throws Exception {
        mockMvc.perform(get("/restaurants").param(param, value)
                        .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 1L)))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(handler);
    }

    @Test
    void shouldTranslateInvalidPaginationToBadRequest() throws Exception {
        when(handler.listRestaurants(0, 0)).thenThrow(new InvalidPaginationException("Invalid size"));

        mockMvc.perform(get("/restaurants").param("size", "0")
                        .header("Authorization", "Bearer " + TestJwt.token("CUSTOMER", 1L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid size"));
    }

    @ParameterizedTest
    @CsvSource({"ADMIN, 403", "OWNER, 403", "EMPLOYEE, 403", "ANONYMOUS, 401", "INVALID, 401"})
    void shouldAllowOnlyASignedCustomerForRestaurantListing(String role, int expected) throws Exception {
        var request = get("/restaurants");
        if (!"ANONYMOUS".equals(role)) {
            String token = "INVALID".equals(role) ? TestJwt.wrongKey() : TestJwt.token(role, 1L);
            request.header("Authorization", "Bearer " + token);
        }

        mockMvc.perform(request).andExpect(status().is(expected));

        verifyNoInteractions(handler);
    }

    private RestaurantRequestDto validRequest() {
        return new RestaurantRequestDto("Restaurant 24", "001234567", "Main Street 123",
                "+573000000000", "https://example.com/logo.png", 42L);
    }

    private ResultActions submit(RestaurantRequestDto request) throws Exception {
        return mockMvc.perform(post("/restaurants").header("Authorization", "Bearer " + TestJwt.token("ADMIN", 99L))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)));
    }
}
