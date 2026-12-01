package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.EmployeeRestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;
import com.pragma.plazoleta.domain.exception.OrderEmployeeMismatchException;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import org.mockito.InOrder;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderReadyUseCaseTest {

    private static final Long ORDER_ID = 1L;
    private static final Long CUSTOMER_ID = 2L;
    private static final Long RESTAURANT_ID = 3L;
    private static final Long EMPLOYEE_ID = 4L;

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-29T14:00:00Z");

    private static final Instant READY_AT =
            Instant.parse("2026-11-29T15:00:00Z");

    private static final String PIN = "038192";

    private static final String PIN_HASH = "a".repeat(64);

    private static final byte[] ENCRYPTED_PIN = new byte[34];

    private static final List<OrderItem> ITEMS =
            List.of(new OrderItem(5L, 2));

    @Mock
    private IOrderPersistencePort orders;

    @Mock
    private IRestaurantPersistencePort restaurants;

    @Mock
    private IDishPersistencePort dishes;

    @Mock
    private IRestaurantEmployeePersistencePort employees;

    @Mock
    private IDeliveryPinPort deliveryPinPort;

    @Captor
    private ArgumentCaptor<Order> orderCaptor;

    @Mock
    private ITraceabilityOutboxPort traceabilityOutbox;

    private OrderUseCase useCase;

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                READY_AT,
                ZoneOffset.UTC
        );

        useCase = new OrderUseCase(
                orders,
                restaurants,
                dishes,
                employees,
                clock,
                deliveryPinPort,
                traceabilityOutbox
        );
    }

    @Test
    void shouldMarkOrderAsReadyAndPersistNotificationData() {

        Order original = order(
                EMPLOYEE_ID,
                OrderStatus.IN_PREPARATION
        );

        givenAccessibleOrder(original);

        givenGeneratedPin();

        useCase.markOrderAsReady(
                ORDER_ID,
                EMPLOYEE_ID
        );

        InOrder calls = inOrder(
                employees,
                orders,
                deliveryPinPort
        );

        calls.verify(employees)
                .findRestaurantIdByEmployeeId(EMPLOYEE_ID);

        calls.verify(orders)
                .findByIdAndRestaurantIdForUpdate(
                        ORDER_ID,
                        RESTAURANT_ID
                );

        calls.verify(deliveryPinPort)
                .generate();

        calls.verify(deliveryPinPort)
                .hash(ORDER_ID, PIN);

        calls.verify(deliveryPinPort)
                .encrypt(ORDER_ID, PIN);

        calls.verify(orders)
                .saveReadyOrder(
                        orderCaptor.capture(),
                        eq(PIN_HASH),
                        eq(ENCRYPTED_PIN),
                        eq(READY_AT)
                );

        verifyNoMoreInteractions(
                employees,
                orders,
                deliveryPinPort
        );

        verifyNoInteractions(restaurants, dishes);

        Order ready = orderCaptor.getValue();

        assertEquals(OrderStatus.READY, ready.getStatus());

        assertEquals(ORDER_ID, ready.getId());
        assertEquals(CUSTOMER_ID, ready.getCustomerId());
        assertEquals(RESTAURANT_ID, ready.getRestaurantId());
        assertEquals(EMPLOYEE_ID, ready.getEmployeeId());
        assertEquals(CREATED_AT, ready.getCreatedAt());
        assertEquals(ITEMS, ready.getItems());

        assertEquals(
                OrderStatus.IN_PREPARATION,
                original.getStatus()
        );
        var event = ArgumentCaptor.forClass(TraceabilityEvent.class);
        org.mockito.Mockito.verify(traceabilityOutbox).append(event.capture());
        assertEquals(OrderStatus.IN_PREPARATION, event.getValue().previousStatus());
        assertEquals(OrderStatus.READY, event.getValue().newStatus());
        assertEquals(EMPLOYEE_ID, event.getValue().employeeId());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidOrderId(Long orderId) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.markOrderAsReady(
                        orderId,
                        EMPLOYEE_ID
                )
        );

        verifyNoInteractions(
                orders,
                employees,
                deliveryPinPort
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidEmployeeId(Long employeeId) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.markOrderAsReady(
                        ORDER_ID,
                        employeeId
                )
        );

        verifyNoInteractions(
                orders,
                employees,
                deliveryPinPort
        );
    }

    @Test
    void shouldRejectEmployeeWithoutRestaurantAssociation() {

        when(employees.findRestaurantIdByEmployeeId(EMPLOYEE_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                EmployeeRestaurantNotFoundException.class,
                () -> useCase.markOrderAsReady(
                        ORDER_ID,
                        EMPLOYEE_ID
                )
        );

        verifyNoInteractions(
                orders,
                deliveryPinPort
        );
    }

    @Test
    void shouldRejectMissingOrForeignRestaurantOrder() {

        when(employees.findRestaurantIdByEmployeeId(EMPLOYEE_ID))
                .thenReturn(Optional.of(RESTAURANT_ID));

        when(orders.findByIdAndRestaurantIdForUpdate(
                ORDER_ID,
                RESTAURANT_ID
        )).thenReturn(Optional.empty());

        assertThrows(
                OrderNotFoundException.class,
                () -> useCase.markOrderAsReady(
                        ORDER_ID,
                        EMPLOYEE_ID
                )
        );

        verifyNoInteractions(deliveryPinPort);

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldRejectOrderAssignedToAnotherEmployee() {

        givenAccessibleOrder(
                order(99L, OrderStatus.IN_PREPARATION)
        );

        assertThrows(
                OrderEmployeeMismatchException.class,
                () -> useCase.markOrderAsReady(
                        ORDER_ID,
                        EMPLOYEE_ID
                )
        );

        verifyNoInteractions(deliveryPinPort);

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldRejectAlreadyReadyOrderWithoutGeneratingAnotherPin() {

        givenAccessibleOrder(
                order(EMPLOYEE_ID, OrderStatus.READY)
        );

        assertThrows(
                InvalidOrderStateException.class,
                () -> useCase.markOrderAsReady(
                        ORDER_ID,
                        EMPLOYEE_ID
                )
        );

        verifyNoInteractions(deliveryPinPort);

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldPropagatePinGenerationFailureWithoutPersisting() {

        givenAccessibleOrder(
                order(EMPLOYEE_ID, OrderStatus.IN_PREPARATION)
        );

        var failure = new IllegalStateException(
                "PIN generation failed"
        );

        when(deliveryPinPort.generate())
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.markOrderAsReady(
                                ORDER_ID,
                                EMPLOYEE_ID
                        )
                )
        );

        verify(deliveryPinPort, never())
                .hash(anyLong(), anyString());

        verify(deliveryPinPort, never())
                .encrypt(anyLong(), anyString());

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldPropagateHashFailureWithoutPersisting() {

        givenAccessibleOrder(
                order(EMPLOYEE_ID, OrderStatus.IN_PREPARATION)
        );

        when(deliveryPinPort.generate())
                .thenReturn(PIN);

        var failure = new IllegalStateException(
                "PIN hashing failed"
        );

        when(deliveryPinPort.hash(ORDER_ID, PIN))
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.markOrderAsReady(
                                ORDER_ID,
                                EMPLOYEE_ID
                        )
                )
        );

        verify(deliveryPinPort, never())
                .encrypt(anyLong(), anyString());

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldPropagateEncryptionFailureWithoutPersisting() {

        givenAccessibleOrder(
                order(EMPLOYEE_ID, OrderStatus.IN_PREPARATION)
        );

        when(deliveryPinPort.generate())
                .thenReturn(PIN);

        when(deliveryPinPort.hash(ORDER_ID, PIN))
                .thenReturn(PIN_HASH);

        var failure = new IllegalStateException(
                "PIN encryption failed"
        );

        when(deliveryPinPort.encrypt(ORDER_ID, PIN))
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.markOrderAsReady(
                                ORDER_ID,
                                EMPLOYEE_ID
                        )
                )
        );

        verify(orders, never())
                .saveReadyOrder(
                        any(),
                        anyString(),
                        any(byte[].class),
                        any()
                );
    }

    @Test
    void shouldPropagatePersistenceFailureWithoutRetrying() {

        givenAccessibleOrder(
                order(EMPLOYEE_ID, OrderStatus.IN_PREPARATION)
        );

        givenGeneratedPin();

        var failure = new IllegalStateException(
                "Order persistence failed"
        );

        doThrow(failure)
                .when(orders)
                .saveReadyOrder(
                        any(Order.class),
                        eq(PIN_HASH),
                        eq(ENCRYPTED_PIN),
                        eq(READY_AT)
                );

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.markOrderAsReady(
                                ORDER_ID,
                                EMPLOYEE_ID
                        )
                )
        );

        verify(orders, times(1))
                .saveReadyOrder(
                        any(Order.class),
                        eq(PIN_HASH),
                        eq(ENCRYPTED_PIN),
                        eq(READY_AT)
                );

        verify(deliveryPinPort, times(1))
                .generate();
    }

    private void givenAccessibleOrder(Order order) {

        when(employees.findRestaurantIdByEmployeeId(EMPLOYEE_ID))
                .thenReturn(Optional.of(RESTAURANT_ID));

        when(orders.findByIdAndRestaurantIdForUpdate(
                ORDER_ID,
                RESTAURANT_ID
        )).thenReturn(Optional.of(order));
    }

    private void givenGeneratedPin() {

        when(deliveryPinPort.generate())
                .thenReturn(PIN);

        when(deliveryPinPort.hash(ORDER_ID, PIN))
                .thenReturn(PIN_HASH);

        when(deliveryPinPort.encrypt(ORDER_ID, PIN))
                .thenReturn(ENCRYPTED_PIN);
    }

    private Order order(
            Long employeeId,
            OrderStatus status
    ) {

        return Order.restore(
                ORDER_ID,
                CUSTOMER_ID,
                RESTAURANT_ID,
                employeeId,
                CREATED_AT,
                status,
                ITEMS
        );
    }
}