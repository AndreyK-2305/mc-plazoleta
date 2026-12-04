package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.DishRestaurantMismatchException;
import com.pragma.plazoleta.domain.exception.InactiveDishException;
import com.pragma.plazoleta.domain.exception.InvalidOrderException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.model.DeliveryResult;
import com.pragma.plazoleta.domain.model.DeliveryPinState;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;
import com.pragma.plazoleta.domain.model.TraceabilityEvent;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import org.junit.jupiter.params.provider.EnumSource;

import static org.mockito.ArgumentMatchers.eq;

@ExtendWith(MockitoExtension.class)
class OrderUseCaseTest {

    private static final long CUSTOMER_ID = 1L;
    private static final long RESTAURANT_ID = 2L;
    private static final long FIRST_DISH_ID = 7L;
    private static final long SECOND_DISH_ID = 8L;
    private static final long DELIVERY_ORDER_ID = 100L;
    private static final long DELIVERY_EMPLOYEE_ID = 3L;

    private static final String DELIVERY_PIN = "038192";
    private static final String DELIVERY_HASH = "a".repeat(64);

    private static final Instant CREATED_AT =
            Instant.parse("2026-11-29T15:30:00Z");

    private static final OrderItem ITEM =
            new OrderItem(FIRST_DISH_ID, 2);

    private static final List<OrderItem> ITEMS =
            List.of(ITEM);

    @Mock
    private IOrderPersistencePort orderPersistencePort;

    @Mock
    private IRestaurantPersistencePort restaurantPersistencePort;

    @Mock
    private IDishPersistencePort dishPersistencePort;

    @Mock
    private IRestaurantEmployeePersistencePort restaurantEmployeePersistencePort;

    @Mock
    private IDeliveryPinPort deliveryPinPort;

    @Captor
    private ArgumentCaptor<Order> savedOrder;

    @Mock
    private ITraceabilityOutboxPort traceabilityOutbox;

    private OrderUseCase useCase;

    @BeforeEach
    void setUp() {

        Clock clock = Clock.fixed(
                CREATED_AT,
                ZoneOffset.UTC
        );

        useCase = new OrderUseCase(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort,
                restaurantEmployeePersistencePort,
                clock,
                deliveryPinPort,
                traceabilityOutbox
        );
    }

    @Test
    void shouldCreatePendingOrderForOneDishAndReturnGeneratedId() {

        givenExistingRestaurantAndNoActiveOrder();

        List<Long> dishIds = List.of(FIRST_DISH_ID);

        when(dishPersistencePort.findAllByIds(dishIds))
                .thenReturn(List.of(
                        dish(FIRST_DISH_ID, RESTAURANT_ID, true)
                ));

        when(orderPersistencePort.saveOrder(any(Order.class)))
                .thenReturn(101L);

        Long orderId = useCase.createOrder(
                CUSTOMER_ID,
                RESTAURANT_ID,
                ITEMS
        );

        assertEquals(101L, orderId);

        InOrder calls = inOrder(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );

        calls.verify(orderPersistencePort)
                .existsActiveOrderByCustomerId(CUSTOMER_ID);

        calls.verify(restaurantPersistencePort)
                .existsById(RESTAURANT_ID);

        calls.verify(dishPersistencePort)
                .findAllByIds(dishIds);

        calls.verify(orderPersistencePort)
                .saveOrder(savedOrder.capture());

        verifyNoMoreInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );

        Order order = savedOrder.getValue();

        assertNull(order.getId());
        assertEquals(CUSTOMER_ID, order.getCustomerId());
        assertEquals(RESTAURANT_ID, order.getRestaurantId());
        assertNull(order.getEmployeeId());
        assertEquals(OrderStatus.PENDING, order.getStatus());
        assertEquals(CREATED_AT, order.getCreatedAt());
        assertEquals(ITEMS, order.getItems());
        verifyTransition(null, OrderStatus.PENDING, null);
    }

    @Test
    void shouldLoadAllDishesInOneCallAndPreserveRequestedOrderAndQuantities() {

        givenExistingRestaurantAndNoActiveOrder();

        List<OrderItem> items = List.of(
                ITEM,
                new OrderItem(SECOND_DISH_ID, 5)
        );

        List<Long> dishIds = List.of(
                FIRST_DISH_ID,
                SECOND_DISH_ID
        );

        when(dishPersistencePort.findAllByIds(dishIds))
                .thenReturn(List.of(
                        dish(SECOND_DISH_ID, RESTAURANT_ID, true),
                        dish(FIRST_DISH_ID, RESTAURANT_ID, true)
                ));

        when(orderPersistencePort.saveOrder(any(Order.class)))
                .thenReturn(102L);

        assertEquals(
                102L,
                useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        items
                )
        );

        verify(dishPersistencePort)
                .findAllByIds(dishIds);

        verifyNoMoreInteractions(dishPersistencePort);

        verify(orderPersistencePort)
                .saveOrder(savedOrder.capture());

        assertEquals(
                items,
                savedOrder.getValue().getItems()
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidCustomerBeforeAccessingPersistence(
            Long customerId
    ) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.createOrder(
                        customerId,
                        RESTAURANT_ID,
                        ITEMS
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidRestaurantBeforeAccessingPersistence(
            Long restaurantId
    ) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        restaurantId,
                        ITEMS
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @ParameterizedTest
    @NullAndEmptySource
    void shouldRejectMissingItemsBeforeAccessingPersistence(
            List<OrderItem> items
    ) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        items
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectNullItemBeforeAccessingPersistence() {

        List<OrderItem> items = Arrays.asList(
                ITEM,
                null
        );

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        items
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectRepeatedDishEvenIfQuantitiesDiffer() {

        List<OrderItem> items = List.of(
                ITEM,
                new OrderItem(FIRST_DISH_ID, 1)
        );

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        items
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectCustomerWithAnActiveOrderBeforeCheckingRestaurant() {

        when(orderPersistencePort
                .existsActiveOrderByCustomerId(CUSTOMER_ID))
                .thenReturn(true);

        assertThrows(
                ActiveOrderAlreadyExistsException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        ITEMS
                )
        );

        verify(orderPersistencePort)
                .existsActiveOrderByCustomerId(CUSTOMER_ID);

        verifyNoMoreInteractions(orderPersistencePort);

        verifyNoInteractions(
                restaurantPersistencePort,
                dishPersistencePort
        );
    }

    @Test
    void shouldRejectNonexistentRestaurantBeforeFetchingDishes() {

        when(orderPersistencePort
                .existsActiveOrderByCustomerId(CUSTOMER_ID))
                .thenReturn(false);

        when(restaurantPersistencePort.existsById(RESTAURANT_ID))
                .thenReturn(false);

        assertThrows(
                RestaurantNotFoundException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        ITEMS
                )
        );

        verifyNoInteractions(dishPersistencePort);

        verify(orderPersistencePort, never())
                .saveOrder(any(Order.class));
    }

    @ParameterizedTest
    @MethodSource("incompleteCatalogs")
    void shouldRejectAnOrderWhenAnyRequestedDishIsMissing(
            List<Dish> returnedDishes
    ) {

        givenExistingRestaurantAndNoActiveOrder();

        List<OrderItem> items = List.of(
                ITEM,
                new OrderItem(SECOND_DISH_ID, 1)
        );

        List<Long> dishIds = List.of(
                FIRST_DISH_ID,
                SECOND_DISH_ID
        );

        when(dishPersistencePort.findAllByIds(dishIds))
                .thenReturn(returnedDishes);

        assertThrows(
                DishNotFoundException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        items
                )
        );

        verify(dishPersistencePort)
                .findAllByIds(dishIds);

        verifyNoMoreInteractions(dishPersistencePort);

        verify(orderPersistencePort, never())
                .saveOrder(any(Order.class));
    }

    private static Stream<Arguments> incompleteCatalogs() {

        Dish firstDish = dish(
                FIRST_DISH_ID,
                RESTAURANT_ID,
                true
        );

        return Stream.of(
                Arguments.of(List.of()),
                Arguments.of(List.of(firstDish)),
                Arguments.of(List.of(
                        firstDish,
                        dish(99L, RESTAURANT_ID, true)
                ))
        );
    }

    @Test
    void shouldRejectDishFromAnotherRestaurant() {

        givenExistingRestaurantAndNoActiveOrder();

        when(dishPersistencePort
                .findAllByIds(List.of(FIRST_DISH_ID)))
                .thenReturn(List.of(
                        dish(FIRST_DISH_ID, 99L, true)
                ));

        assertThrows(
                DishRestaurantMismatchException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        ITEMS
                )
        );

        verify(orderPersistencePort, never())
                .saveOrder(any(Order.class));
    }

    @Test
    void shouldRejectInactiveDish() {

        givenExistingRestaurantAndNoActiveOrder();

        when(dishPersistencePort
                .findAllByIds(List.of(FIRST_DISH_ID)))
                .thenReturn(List.of(
                        dish(FIRST_DISH_ID, RESTAURANT_ID, false)
                ));

        assertThrows(
                InactiveDishException.class,
                () -> useCase.createOrder(
                        CUSTOMER_ID,
                        RESTAURANT_ID,
                        ITEMS
                )
        );

        verify(orderPersistencePort, never())
                .saveOrder(any(Order.class));
    }

    @Test
    void shouldPropagateDishLookupFailureWithoutSavingOrder() {

        givenExistingRestaurantAndNoActiveOrder();

        var failure = new IllegalStateException(
                "Dish storage unavailable"
        );

        when(dishPersistencePort
                .findAllByIds(List.of(FIRST_DISH_ID)))
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.createOrder(
                                CUSTOMER_ID,
                                RESTAURANT_ID,
                                ITEMS
                        )
                )
        );

        verify(orderPersistencePort, never())
                .saveOrder(any(Order.class));
    }

    @Test
    void shouldPropagateSaveFailureWithoutRetrying() {

        givenExistingRestaurantAndNoActiveOrder();

        when(dishPersistencePort
                .findAllByIds(List.of(FIRST_DISH_ID)))
                .thenReturn(List.of(
                        dish(FIRST_DISH_ID, RESTAURANT_ID, true)
                ));

        var failure = new IllegalStateException(
                "Order storage unavailable"
        );

        when(orderPersistencePort.saveOrder(any(Order.class)))
                .thenThrow(failure);

        assertSame(
                failure,
                assertThrows(
                        IllegalStateException.class,
                        () -> useCase.createOrder(
                                CUSTOMER_ID,
                                RESTAURANT_ID,
                                ITEMS
                        )
                )
        );

        verify(orderPersistencePort)
                .existsActiveOrderByCustomerId(CUSTOMER_ID);

        verify(orderPersistencePort)
                .saveOrder(any(Order.class));

        verifyNoMoreInteractions(orderPersistencePort);
    }

    @Test
    void shouldDeliverOrderWithCorrectPin() {

        givenReadyOrderForDelivery(
                new DeliveryPinState(DELIVERY_HASH, 0, null)
        );

        when(deliveryPinPort.matches(
                DELIVERY_ORDER_ID,
                DELIVERY_PIN,
                DELIVERY_HASH
        )).thenReturn(true);

        assertEquals(
                DeliveryResult.DELIVERED,
                useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verify(orderPersistencePort).saveDeliveredOrder(
                savedOrder.capture(),
                org.mockito.ArgumentMatchers.eq(CREATED_AT)
        );

        assertEquals(
                OrderStatus.DELIVERED,
                savedOrder.getValue().getStatus()
        );

        verify(orderPersistencePort, never())
                .saveDeliveryPinFailure(any(),
                        org.mockito.ArgumentMatchers.anyInt(), any());
        verifyTransition(OrderStatus.READY, OrderStatus.DELIVERED, DELIVERY_EMPLOYEE_ID);
    }

    @Test
    void shouldRegisterFailureWhenPinIsIncorrect() {

        Order order = givenReadyOrderForDelivery(
                new DeliveryPinState(DELIVERY_HASH, 0, null)
        );

        when(deliveryPinPort.matches(
                DELIVERY_ORDER_ID,
                DELIVERY_PIN,
                DELIVERY_HASH
        )).thenReturn(false);

        assertEquals(
                DeliveryResult.INVALID_PIN,
                useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verify(orderPersistencePort)
                .saveDeliveryPinFailure(order, 1, null);

        verify(orderPersistencePort, never())
                .saveDeliveredOrder(any(), any());
        verifyNoInteractions(traceabilityOutbox);
    }

    @Test
    void shouldLockDeliveryAfterFifthFailedAttempt() {

        Order order = givenReadyOrderForDelivery(
                new DeliveryPinState(DELIVERY_HASH, 4, null)
        );

        when(deliveryPinPort.matches(
                DELIVERY_ORDER_ID,
                DELIVERY_PIN,
                DELIVERY_HASH
        )).thenReturn(false);

        assertEquals(
                DeliveryResult.TOO_MANY_ATTEMPTS,
                useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verify(orderPersistencePort)
                .saveDeliveryPinFailure(
                        order,
                        5,
                        CREATED_AT.plusSeconds(300)
                );

        verify(orderPersistencePort, never())
                .saveDeliveredOrder(any(), any());
    }

    @Test
    void shouldRejectDeliveryWhilePinIsLocked() {

        givenReadyOrderForDelivery(
                new DeliveryPinState(
                        DELIVERY_HASH,
                        5,
                        CREATED_AT.plusSeconds(60)
                )
        );

        assertEquals(
                DeliveryResult.TOO_MANY_ATTEMPTS,
                useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verifyNoInteractions(deliveryPinPort);

        verify(orderPersistencePort, never())
                .saveDeliveredOrder(any(), any());
    }

    @Test
    void shouldResetAttemptsAfterLockExpires() {

        Order order = givenReadyOrderForDelivery(
                new DeliveryPinState(
                        DELIVERY_HASH,
                        5,
                        CREATED_AT.minusSeconds(1)
                )
        );

        when(deliveryPinPort.matches(
                DELIVERY_ORDER_ID,
                DELIVERY_PIN,
                DELIVERY_HASH
        )).thenReturn(false);

        assertEquals(
                DeliveryResult.INVALID_PIN,
                useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verify(orderPersistencePort)
                .saveDeliveryPinFailure(order, 1, null);
    }

    @Test
    void shouldRejectDeliveryWithoutRegisteredPin() {

        givenReadyOrderForDelivery(
                new DeliveryPinState(null, 0, null)
        );

        assertThrows(
                InvalidOrderStateException.class,
                () -> useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        DELIVERY_PIN
                )
        );

        verifyNoInteractions(deliveryPinPort);

        verify(orderPersistencePort, never())
                .saveDeliveredOrder(any(), any());
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "", "12345", "1234567", "abcdef"
    })
    void shouldRejectInvalidDeliveryPin(String pin) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.deliverOrder(
                        DELIVERY_ORDER_ID,
                        DELIVERY_EMPLOYEE_ID,
                        pin
                )
        );

        verifyNoInteractions(
                orderPersistencePort,
                restaurantEmployeePersistencePort,
                deliveryPinPort
        );
    }

    @Test
    void shouldCancelPendingOrderAndPersistTransition() {

        Order order = Order.restore(
                100L, CUSTOMER_ID, RESTAURANT_ID, null,
                CREATED_AT, OrderStatus.PENDING, ITEMS
        );

        when(orderPersistencePort
                .findByIdAndCustomerIdForUpdate(100L, CUSTOMER_ID))
                .thenReturn(Optional.of(order));

        useCase.cancelOrder(100L, CUSTOMER_ID);

        verify(orderPersistencePort).updateOrder(
                savedOrder.capture(),
                eq(OrderStatus.PENDING)
        );

        assertEquals(
                OrderStatus.CANCELLED,
                savedOrder.getValue().getStatus()
        );

        verifyNoInteractions(deliveryPinPort);
        verifyTransition(OrderStatus.PENDING, OrderStatus.CANCELLED, null);
    }

    @Test
    void shouldRejectCancellationWhenOrderIsNotFound() {

        when(orderPersistencePort
                .findByIdAndCustomerIdForUpdate(100L, CUSTOMER_ID))
                .thenReturn(Optional.empty());

        assertThrows(
                OrderNotFoundException.class,
                () -> useCase.cancelOrder(100L, CUSTOMER_ID)
        );

        verify(orderPersistencePort, never())
                .updateOrder(any(), any());
    }

    @ParameterizedTest
    @EnumSource(
            value = OrderStatus.class,
            names = {"PENDING"},
            mode = EnumSource.Mode.EXCLUDE
    )
    void shouldNotPersistCancellationFromInvalidState(OrderStatus status) {

        Order order = Order.restore(
                100L, CUSTOMER_ID, RESTAURANT_ID, 3L,
                CREATED_AT, status, ITEMS
        );

        when(orderPersistencePort
                .findByIdAndCustomerIdForUpdate(100L, CUSTOMER_ID))
                .thenReturn(Optional.of(order));

        assertThrows(
                InvalidOrderStateException.class,
                () -> useCase.cancelOrder(100L, CUSTOMER_ID)
        );

        verify(orderPersistencePort, never())
                .updateOrder(any(), any());
        verifyNoInteractions(traceabilityOutbox);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectCancellationWithInvalidOrderId(Long orderId) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.cancelOrder(orderId, CUSTOMER_ID)
        );

        verifyNoInteractions(orderPersistencePort);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectCancellationWithInvalidCustomerId(Long customerId) {

        assertThrows(
                InvalidOrderException.class,
                () -> useCase.cancelOrder(100L, customerId)
        );

        verifyNoInteractions(orderPersistencePort);
    }

    private void givenExistingRestaurantAndNoActiveOrder() {

        when(orderPersistencePort
                .existsActiveOrderByCustomerId(CUSTOMER_ID))
                .thenReturn(false);

        when(restaurantPersistencePort.existsById(RESTAURANT_ID))
                .thenReturn(true);
    }

    private static Dish dish(
            long dishId,
            long restaurantId,
            boolean active
    ) {

        Dish dish = Dish.builder()
                .name("Burger")
                .price(15000)
                .description("Classic burger")
                .imageUrl("https://example.com/burger.png")
                .restaurantId(restaurantId)
                .categoryId(1L)
                .build();

        dish.setId(dishId);
        dish.setActive(active);

        return dish;
    }

    private Order givenReadyOrderForDelivery(
            DeliveryPinState pinState
    ) {

        Order order = Order.restore(
                DELIVERY_ORDER_ID,
                CUSTOMER_ID,
                RESTAURANT_ID,
                DELIVERY_EMPLOYEE_ID,
                CREATED_AT,
                OrderStatus.READY,
                ITEMS
        );

        when(restaurantEmployeePersistencePort
                .findRestaurantIdByEmployeeId(DELIVERY_EMPLOYEE_ID))
                .thenReturn(Optional.of(RESTAURANT_ID));

        when(orderPersistencePort
                .findByIdAndRestaurantIdForUpdate(
                        DELIVERY_ORDER_ID,
                        RESTAURANT_ID
                ))
                .thenReturn(Optional.of(order));

        when(orderPersistencePort.getDeliveryPinState(order))
                .thenReturn(pinState);

        return order;
    }

    private void verifyTransition(OrderStatus previous, OrderStatus next, Long employeeId) {
        ArgumentCaptor<TraceabilityEvent> captor = ArgumentCaptor.forClass(TraceabilityEvent.class);
        verify(traceabilityOutbox).append(captor.capture());
        TraceabilityEvent event = captor.getValue();
        assertEquals(previous, event.previousStatus());
        assertEquals(next, event.newStatus());
        assertEquals(CREATED_AT, event.occurredAt());
        assertEquals(employeeId, event.employeeId());
    }
}