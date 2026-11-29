package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.handler.IOrderHandler;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.DishRestaurantMismatchException;
import com.pragma.plazoleta.domain.exception.DomainException;
import com.pragma.plazoleta.domain.exception.EmployeeRestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.InactiveDishException;
import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.infrastructure.configuration.JwtConfiguration;
import com.pragma.plazoleta.infrastructure.configuration.SecurityConfiguration;
import com.pragma.plazoleta.support.TestJwt;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.json.JsonCompareMode;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OrderRestController.class)
@Import({SecurityConfiguration.class, JwtConfiguration.class})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class OrderRestControllerTest {

    private static final long CUSTOMER_ID = 17L;
    private static final String VALID_REQUEST = """
            {"restaurantId":1,"items":[{"dishId":5,"quantity":2}]}
            """;

    @Autowired private MockMvc mockMvc;
    @MockitoBean private IOrderHandler handler;

    @Test
    void shouldCreateOrderUsingOnlyTheJwtSubjectAsCustomerId() throws Exception {
        when(handler.createOrder(any(), eq(CUSTOMER_ID))).thenReturn(new OrderResponseDto(42L));

        mockMvc.perform(request(VALID_REQUEST).header("Authorization", "Bearer " + customerToken())
                        .param("customerId", "99").header("X-Customer-Id", "98"))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Location"))
                .andExpect(content().json("{\"orderId\":42}", JsonCompareMode.STRICT));

        verify(handler).createOrder(argThat(order -> order.getRestaurantId().equals(1L)
                && order.getItems().size() == 1 && order.getItems().getFirst().getDishId().equals(5L)
                && order.getItems().getFirst().getQuantity().equals(2)), eq(CUSTOMER_ID));
    }

    @Test
    void shouldAcceptTheLargestValidLongAndInteger() throws Exception {
        when(handler.createOrder(any(), eq(CUSTOMER_ID))).thenReturn(new OrderResponseDto(42L));

        submit(orderBody(Long.toString(Long.MAX_VALUE), Long.toString(Long.MAX_VALUE), Integer.toString(Integer.MAX_VALUE)))
                .andExpect(status().isCreated());

        verify(handler).createOrder(argThat(order -> order.getRestaurantId().equals(Long.MAX_VALUE)
                && order.getItems().getFirst().getDishId().equals(Long.MAX_VALUE)
                && order.getItems().getFirst().getQuantity().equals(Integer.MAX_VALUE)), eq(CUSTOMER_ID));
    }

    @ParameterizedTest
    @CsvSource({"ADMIN,403", "OWNER,403", "EMPLOYEE,403", "ABSENT,401", "INVALID,401", "EXPIRED,401"})
    void shouldRejectUnauthorizedRequestsBeforeInvokingHandler(String identity, int expectedStatus) throws Exception {
        String token = switch (identity) {
            case "ABSENT" -> null;
            case "INVALID" -> TestJwt.wrongKey();
            case "EXPIRED" -> TestJwt.token(claims -> claims.claim("role", "CUSTOMER")
                    .expirationTime(Date.from(Instant.now().minusSeconds(180))));
            default -> TestJwt.token(identity, CUSTOMER_ID);
        };
        var request = request(VALID_REQUEST);
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }

        mockMvc.perform(request).andExpect(status().is(expectedStatus));
        verifyNoInteractions(handler);
    }

    @Test
    void shouldDenyGetOrderEvenForCustomers() throws Exception {
        mockMvc.perform(get("/orders/42").header("Authorization", "Bearer " + customerToken()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(handler);
    }

    @Test
    void shouldUseEmployeeSubjectAndPaginationDefaultsIgnoringUnboundIdentifiers() throws Exception {
        PaginatedResponseDto<OrderDetailResponseDto> page = new PaginatedResponseDto<>(List.of(), 0, 10, 0, 0);
        when(handler.listOrders(91L, OrderStatus.PENDING, 0, 10)).thenReturn(page);

        mockMvc.perform(get("/orders").param("status", "PENDING").param("employeeId", "92")
                        .param("restaurantId", "4").param("customerId", "71")
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 91L)))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                        {"content":[],"page":0,"size":10,"totalElements":0,"totalPages":0}
                        """, JsonCompareMode.STRICT));

        verify(handler).listOrders(91L, OrderStatus.PENDING, 0, 10);
    }

    @ParameterizedTest
    @CsvSource({"ADMIN,403", "OWNER,403", "CUSTOMER,403", "ABSENT,401", "INVALID,401"})
    void shouldAllowOnlyEmployeesToGetOrders(String identity, int expectedStatus) throws Exception {
        var request = get("/orders").param("status", "PENDING");
        if (!"ABSENT".equals(identity)) {
            String token = "INVALID".equals(identity) ? TestJwt.wrongKey() : TestJwt.token(identity, 91L);
            request.header("Authorization", "Bearer " + token);
        }

        mockMvc.perform(request).andExpect(status().is(expectedStatus));
        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "pending", "PENDING ", "READY,PENDING", "1", "UNKNOWN"})
    void shouldRequireAnExactStatusValue(String statusValue) throws Exception {
        mockMvc.perform(get("/orders").param("status", statusValue)
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 91L)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid order status"));
        verifyNoInteractions(handler);
    }

    @Test
    void shouldRejectMissingStatus() throws Exception {
        mockMvc.perform(get("/orders").header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 91L)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @CsvSource({"page,foo", "page,2147483648", "size,1.5"})
    void shouldRejectInvalidNumericQueryTypes(String name, String value) throws Exception {
        mockMvc.perform(get("/orders").param("status", "PENDING").param(name, value)
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 91L)))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(handler);
    }

    @Test
    void shouldReturnForbiddenForEmployeeWithoutAssociation() throws Exception {
        when(handler.listOrders(91L, OrderStatus.PENDING, 0, 10)).thenThrow(new EmployeeRestaurantNotFoundException());

        mockMvc.perform(get("/orders").param("status", "PENDING")
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 91L)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("Employee is not associated with a restaurant"));
    }

    @ParameterizedTest
    @MethodSource("invalidFields")
    void shouldReturnValidationErrorsForMissingOrInvalidFields(String body, String field) throws Exception {
        submit(body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Request validation failed"))
                .andExpect(jsonPath("$.errors['" + field + "']").isString());
        verifyNoInteractions(handler);
    }

    static Stream<Arguments> invalidFields() {
        return Stream.of(
                Arguments.of("{}", "restaurantId"),
                Arguments.of("{\"items\":[]}", "restaurantId"),
                Arguments.of(orderBody("null", "5", "2"), "restaurantId"),
                Arguments.of(orderBody("0", "5", "2"), "restaurantId"),
                Arguments.of(orderBody("-1", "5", "2"), "restaurantId"),
                Arguments.of("{\"restaurantId\":1}", "items"),
                Arguments.of("{\"restaurantId\":1,\"items\":null}", "items"),
                Arguments.of("{\"restaurantId\":1,\"items\":[]}", "items"),
                Arguments.of("{\"restaurantId\":1,\"items\":[null]}", "items[0]"),
                Arguments.of("{\"restaurantId\":1,\"items\":[{\"quantity\":2}]}", "items[0].dishId"),
                Arguments.of(orderBody("1", "null", "2"), "items[0].dishId"),
                Arguments.of(orderBody("1", "0", "2"), "items[0].dishId"),
                Arguments.of(orderBody("1", "-1", "2"), "items[0].dishId"),
                Arguments.of("{\"restaurantId\":1,\"items\":[{\"dishId\":5}]}", "items[0].quantity"),
                Arguments.of(orderBody("1", "5", "null"), "items[0].quantity"),
                Arguments.of(orderBody("1", "5", "0"), "items[0].quantity"),
                Arguments.of(orderBody("1", "5", "-1"), "items[0].quantity")
        );
    }

    @ParameterizedTest
    @MethodSource("unreadableBodies")
    void shouldRejectCoercionOverflowAndMalformedJson(String body) throws Exception {
        assertUnreadable(body);
    }

    static Stream<String> unreadableBodies() {
        Stream<String> commonInvalidValues = Stream.of("1.0", "1e0", "true", "\"1\"", "[]", "{}");
        Stream<String> numericCoercion = commonInvalidValues.flatMap(value -> Stream.of(
                orderBody(value, "5", "2"), orderBody("1", value, "2"), orderBody("1", "5", value)));
        return Stream.concat(numericCoercion, Stream.of(
                orderBody("9223372036854775808", "5", "2"),
                orderBody("1", "-9223372036854775809", "2"),
                orderBody("1", "5", "2147483648"),
                orderBody("1", "5", "-2147483649"),
                "{\"restaurantId\":1,\"items\":{\"dishId\":5,\"quantity\":2}}",
                "{\"restaurantId\":1,\"items\":[5]}", "[]", "{"
        ));
    }

    @ParameterizedTest
    @ValueSource(strings = {"customerId", "employeeId", "status", "createdAt", "id", "orderId", "unrecognized"})
    void shouldRejectExtraFieldsOnOrdersAndItems(String field) throws Exception {
        assertUnreadable("{\"restaurantId\":1,\"items\":[{\"dishId\":5,\"quantity\":2}],\"" + field + "\":null}");
        assertUnreadable("{\"restaurantId\":1,\"items\":[{\"dishId\":5,\"quantity\":2,\"" + field + "\":null}]}");
    }

    @ParameterizedTest
    @MethodSource("domainErrors")
    void shouldReturnExpectedStatusAndOnlyTheDomainMessage(DomainException failure, int code) throws Exception {
        when(handler.createOrder(any(), eq(CUSTOMER_ID))).thenThrow(failure);

        submit(VALID_REQUEST)
                .andExpect(status().is(code))
                .andExpect(jsonPath("$.message").value(failure.getMessage()))
                .andExpect(jsonPath("$.errors").doesNotExist())
                .andExpect(jsonPath("$.trace").doesNotExist());
    }

    static Stream<Arguments> domainErrors() {
        return Stream.of(
                Arguments.of(new InvalidOrderException("Order must contain only one item per dish"), 400),
                Arguments.of(new DishRestaurantMismatchException(), 400),
                Arguments.of(new RestaurantNotFoundException(), 404),
                Arguments.of(new DishNotFoundException(), 404),
                Arguments.of(new ActiveOrderAlreadyExistsException(), 409),
                Arguments.of(new InactiveDishException(), 409)
        );
    }

    @Test
    void shouldLeaveUnrelatedDataIntegrityFailuresToTheDefaultInternalErrorHandling() {
        var failure = new DataIntegrityViolationException("Unexpected database error");
        when(handler.createOrder(any(), eq(CUSTOMER_ID))).thenThrow(failure);

        assertSame(failure, assertThrows(ServletException.class, () -> submit(VALID_REQUEST)).getCause());
    }

    private void assertUnreadable(String body) throws Exception {
        submit(body)
                .andExpect(status().isBadRequest())
                .andExpect(content().json("{\"message\":\"Invalid order request body\"}", JsonCompareMode.STRICT));
        verifyNoInteractions(handler);
    }

    private ResultActions submit(String body) throws Exception {
        return mockMvc.perform(request(body).header("Authorization", "Bearer " + customerToken()));
    }

    private static MockHttpServletRequestBuilder request(String body) {
        return post("/orders").contentType(MediaType.APPLICATION_JSON).content(body);
    }

    private static String customerToken() {
        return TestJwt.token("CUSTOMER", CUSTOMER_ID);
    }

    private static String orderBody(String restaurant, String dish, String quantity) {
        return "{\"restaurantId\":%s,\"items\":[{\"dishId\":%s,\"quantity\":%s}]}".formatted(restaurant, dish, quantity);
    }
}
