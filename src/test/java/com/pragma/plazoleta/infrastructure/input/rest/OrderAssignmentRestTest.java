package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.handler.IOrderHandler;
import com.pragma.plazoleta.infrastructure.configuration.JwtConfiguration;
import com.pragma.plazoleta.infrastructure.configuration.SecurityConfiguration;
import com.pragma.plazoleta.support.TestJwt;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(OrderRestController.class)
@Import({SecurityConfiguration.class, JwtConfiguration.class})
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class OrderAssignmentRestTest {
    @Autowired MockMvc mvc;
    @MockitoBean IOrderHandler handler;

    @Test void shouldAssignToAuthenticatedEmployee() throws Exception {
        mvc.perform(patch("/orders/1/assign").header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 5L)))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        verify(handler).assignOrder(1L, 5L);
    }

    @ParameterizedTest @CsvSource({"ADMIN,403", "OWNER,403", "CUSTOMER,403", "ABSENT,401", "INVALID,401", "EXPIRED,401"})
    void shouldRejectUnauthorizedCallers(String role, int expected) throws Exception {
        var request = patch("/orders/1/assign");
        if (!role.equals("ABSENT")) {
            String token = switch (role) {
                case "INVALID" -> TestJwt.wrongKey();
                case "EXPIRED" -> TestJwt.token(claims -> claims.claim("role", "EMPLOYEE")
                        .expirationTime(java.util.Date.from(java.time.Instant.now().minusSeconds(180))));
                default -> TestJwt.token(role, 5L);
            };
            request.header("Authorization", "Bearer " + token);
        }
        mvc.perform(request).andExpect(status().is(expected));
        verifyNoInteractions(handler);
    }

    @ParameterizedTest
    @CsvSource({"0", "-1", "abc", "9223372036854775808"})
    void shouldRejectInvalidOrderIds(String id) throws Exception {
        whenInvalidIdIsNumeric();
        mvc.perform(patch("/orders/{id}/assign", id)
                        .header("Authorization", "Bearer " + TestJwt.token("EMPLOYEE", 5L)))
                .andExpect(status().isBadRequest());
    }

    private void whenInvalidIdIsNumeric() {
        doThrow(new com.pragma.plazoleta.domain.exception.InvalidOrderException("Order ID must be positive"))
                .when(handler).assignOrder(longThat(id -> id <= 0), eq(5L));
    }
}
