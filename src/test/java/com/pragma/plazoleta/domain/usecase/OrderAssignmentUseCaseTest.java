package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.*;
import com.pragma.plazoleta.domain.model.*;
import com.pragma.plazoleta.domain.spi.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderAssignmentUseCaseTest {
    @Mock IOrderPersistencePort orders;
    @Mock IRestaurantPersistencePort restaurants;
    @Mock IDishPersistencePort dishes;
    @Mock IRestaurantEmployeePersistencePort employees;
    @Mock
    private IDeliveryPinPort deliveryPinPort;
    @Mock ITraceabilityOutboxPort traceabilityOutbox;
    OrderUseCase useCase;
    final Order pending = Order.restore(1L, 2L, 3L, null, Instant.EPOCH, OrderStatus.PENDING, List.of(new OrderItem(4L, 2)));

    @BeforeEach
    void setup() {
        useCase = new OrderUseCase(
                orders,
                restaurants,
                dishes,
                employees,
                Clock.systemUTC(),
                deliveryPinPort,
                traceabilityOutbox
        );
    }
    @Test void shouldAssignUsingTheEmployeesRestaurant() {
        when(employees.findRestaurantIdByEmployeeId(5L)).thenReturn(Optional.of(3L));
        when(orders.findByIdAndRestaurantIdForUpdate(1L, 3L)).thenReturn(Optional.of(pending));
        useCase.assignOrder(1L, 5L);
        ArgumentCaptor<Order> captor = ArgumentCaptor.forClass(Order.class);
        var calls = inOrder(employees, orders);
        calls.verify(employees).findRestaurantIdByEmployeeId(5L);
        calls.verify(orders).findByIdAndRestaurantIdForUpdate(1L, 3L);
        calls.verify(orders).updateOrder(captor.capture(), eq(OrderStatus.PENDING));
        calls.verifyNoMoreInteractions();
        assertEquals(OrderStatus.IN_PREPARATION, captor.getValue().getStatus());
        assertEquals(5L, captor.getValue().getEmployeeId());
        var event = ArgumentCaptor.forClass(TraceabilityEvent.class);
        verify(traceabilityOutbox).append(event.capture());
        assertEquals(OrderStatus.PENDING, event.getValue().previousStatus());
        assertEquals(OrderStatus.IN_PREPARATION, event.getValue().newStatus());
        assertEquals(5L, event.getValue().employeeId());
        assertEquals(1L, event.getValue().orderId());
        assertEquals(3L, event.getValue().restaurantId());
    }

    @ParameterizedTest @CsvSource({"0,5", "-1,5", "1,0", "1,-1"})
    void shouldRejectInvalidIds(long orderId, long employeeId) {
        assertThrows(InvalidOrderException.class, () -> useCase.assignOrder(orderId, employeeId));
        verifyNoInteractions(orders, employees);
    }

    @Test void shouldRejectEmployeeWithoutAssociation() {
        when(employees.findRestaurantIdByEmployeeId(5L)).thenReturn(Optional.empty());
        assertThrows(EmployeeRestaurantNotFoundException.class, () -> useCase.assignOrder(1L, 5L));
        verifyNoInteractions(orders);
    }

    @Test void shouldRejectMissingOrder() {
        when(employees.findRestaurantIdByEmployeeId(5L)).thenReturn(Optional.of(3L));
        when(orders.findByIdAndRestaurantIdForUpdate(1L, 3L)).thenReturn(Optional.empty());
        assertThrows(OrderNotFoundException.class, () -> useCase.assignOrder(1L, 5L));
        verify(orders, never()).updateOrder(any(), any());
    }

    @Test void shouldRejectInvalidStateWithoutSaving() {
        Order ready = Order.restore(1L, 2L, 3L, 6L, Instant.EPOCH, OrderStatus.READY, List.of(new OrderItem(4L, 2)));
        when(employees.findRestaurantIdByEmployeeId(5L)).thenReturn(Optional.of(3L));
        when(orders.findByIdAndRestaurantIdForUpdate(1L, 3L)).thenReturn(Optional.of(ready));
        assertThrows(InvalidOrderStateException.class, () -> useCase.assignOrder(1L, 5L));
        verify(orders, never()).updateOrder(any(), any());
    }
}
