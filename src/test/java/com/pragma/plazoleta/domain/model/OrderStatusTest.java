package com.pragma.plazoleta.domain.model;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderStatusTest {

    @ParameterizedTest
    @CsvSource({"PENDING,true", "IN_PREPARATION,true", "READY,true", "CANCELLED,false", "DELIVERED,false"})
    void shouldClassifyActiveAndTerminalStatuses(OrderStatus status, boolean expectedActive) {
        assertEquals(expectedActive, status.isActive());
    }
}
