package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderItemEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.OrderOutboxEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IOrderEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository.OrderItemRow;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.SQLException;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderJpaAdapterTest {

    private static final long CUSTOMER_ID = 10L;
    private static final long RESTAURANT_ID = 5L;
    private static final long FIRST_DISH_ID = 7L;
    private static final long SECOND_DISH_ID = 8L;
    private static final Instant CREATED_AT = Instant.parse("2026-11-29T12:30:45.123456789Z");

    @Mock private IOrderRepository orders;
    @Mock private IRestaurantRepository restaurants;
    @Mock private IDishRepository dishes;
    @Mock private EntityManager entityManager;

    private final RestaurantEntity restaurant = new RestaurantEntity();
    private final DishEntity firstDish = new DishEntity();
    private final DishEntity secondDish = new DishEntity();
    private OrderJpaAdapter adapter;

    @BeforeEach
    void createAdapter() {
        restaurant.setId(RESTAURANT_ID);
        firstDish.setId(FIRST_DISH_ID);
        secondDish.setId(SECOND_DISH_ID);
        adapter = new OrderJpaAdapter(orders, restaurants, dishes, Mappers.getMapper(IOrderEntityMapper.class), entityManager);
    }

    @Test
    void shouldQueryExactlyTheThreeActiveStates() {
        when(orders.existsByCustomerIdAndStatusIn(CUSTOMER_ID,
                List.of(OrderStatus.PENDING, OrderStatus.IN_PREPARATION, OrderStatus.READY))).thenReturn(true);

        assertTrue(adapter.existsActiveOrderByCustomerId(CUSTOMER_ID));
        verifyNoInteractions(restaurants, dishes, entityManager);
    }

    @Test
    void shouldPersistTheMappedAggregateAndInitialEventBeforeReturningTheId() {
        Order order = orderWithDishes();
        when(orders.saveAndFlush(any(OrderEntity.class))).thenAnswer(invocation -> {
            OrderEntity entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 15L);
            return entity;
        });

        assertEquals(15L, adapter.saveOrder(order));

        ArgumentCaptor<OrderEntity> aggregate = ArgumentCaptor.forClass(OrderEntity.class);
        ArgumentCaptor<OrderOutboxEntity> event = ArgumentCaptor.forClass(OrderOutboxEntity.class);
        var calls = inOrder(orders, entityManager);
        calls.verify(orders).saveAndFlush(aggregate.capture());
        calls.verify(entityManager).persist(event.capture());
        calls.verify(orders).flush();
        calls.verifyNoMoreInteractions();

        OrderEntity saved = aggregate.getValue();
        assertEquals(CUSTOMER_ID, saved.getCustomerId());
        assertSame(restaurant, saved.getRestaurant());
        assertNull(saved.getEmployeeId());
        assertEquals(OrderStatus.PENDING, saved.getStatus());
        assertEquals(Instant.parse("2026-11-29T12:30:45.123456Z"), saved.getCreatedAt());
        assertEquals(List.of(firstDish, secondDish), saved.getItems().stream().map(OrderItemEntity::getDish).toList());
        assertEquals(List.of(2, 5), saved.getItems().stream().map(OrderItemEntity::getQuantity).toList());
        saved.getItems().forEach(item -> assertSame(saved, item.getOrder()));

        OrderOutboxEntity initialEvent = event.getValue();
        assertNotNull(initialEvent.getEventId());
        assertSame(saved, initialEvent.getOrder());
        assertEquals(CUSTOMER_ID, initialEvent.getCustomerId());
        assertEquals(RESTAURANT_ID, initialEvent.getRestaurantId());
        assertNull(initialEvent.getEmployeeId());
        assertNull(initialEvent.getPreviousStatus());
        assertEquals(OrderStatus.PENDING, initialEvent.getNewStatus());
        assertEquals(saved.getCreatedAt(), initialEvent.getOccurredAt());
        assertNull(initialEvent.getPublishedAt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"uk_orders_active_customer", "orders.uk_orders_active_customer"})
    void shouldTranslateTheActiveCustomerDuplicateOnly(String constraint) {
        Order order = orderWithDishes();
        when(orders.saveAndFlush(any(OrderEntity.class))).thenThrow(integrityError(1062, constraint));

        assertThrows(ActiveOrderAlreadyExistsException.class, () -> adapter.saveOrder(order));
        verifyNoInteractions(entityManager);
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "1062, uk_order_items_order_dish", "1062, NULL", "1452, fk_orders_restaurant", "1048, uk_orders_active_customer"
    })
    void shouldPropagateUnrelatedIntegrityFailures(int errorCode, String constraint) {
        Order order = orderWithDishes();
        DataIntegrityViolationException failure = integrityError(errorCode, constraint);
        when(orders.saveAndFlush(any(OrderEntity.class))).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class, () -> adapter.saveOrder(order)));
        verifyNoInteractions(entityManager);
    }

    private Order orderWithDishes() {
        when(restaurants.getReferenceById(RESTAURANT_ID)).thenReturn(restaurant);
        when(dishes.getReferenceById(FIRST_DISH_ID)).thenReturn(firstDish);
        when(dishes.getReferenceById(SECOND_DISH_ID)).thenReturn(secondDish);
        return Order.create(CUSTOMER_ID, RESTAURANT_ID, CREATED_AT,
                List.of(new OrderItem(FIRST_DISH_ID, 2), new OrderItem(SECOND_DISH_ID, 5)));
    }

    @Test
    void shouldRestoreCompleteOrdersPreservingTheOriginalPageOrder() {
        PageRequest request = PageRequest.of(1, 2, Sort.by("createdAt", "id").ascending());
        when(orders.findByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY, request))
                .thenReturn(new PageImpl<>(List.of(header(31L, null), header(30L, 42L)), request, 5));
        List<OrderItemRow> rows = List.of(item(30L, 8L, 9), item(31L, 7L, 2), item(31L, 8L, 3));
        when(orders.findItemsByOrderIds(List.of(31L, 30L))).thenReturn(rows);

        PaginatedResult<Order> page = adapter.listOrders(RESTAURANT_ID, OrderStatus.READY, 1, 2);

        assertEquals(List.of(31L, 30L), page.content().stream().map(Order::getId).toList());
        Order first = page.content().getFirst();
        assertEquals(CUSTOMER_ID, first.getCustomerId());
        assertEquals(RESTAURANT_ID, first.getRestaurantId());
        assertNull(first.getEmployeeId());
        assertEquals(CREATED_AT, first.getCreatedAt());
        assertEquals(OrderStatus.READY, first.getStatus());
        assertEquals(List.of(new OrderItem(7L, 2), new OrderItem(8L, 3)), first.getItems());
        assertEquals(42L, page.content().getLast().getEmployeeId());
        assertEquals(List.of(new OrderItem(8L, 9)), page.content().getLast().getItems());
        assertEquals(1, page.page());
        assertEquals(2, page.size());
        assertEquals(5L, page.totalElements());
        assertEquals(3, page.totalPages());
        verify(orders).findByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY, request);
        verify(orders).findItemsByOrderIds(List.of(31L, 30L));
        verifyNoMoreInteractions(orders);
        verifyNoInteractions(restaurants, dishes, entityManager);
    }

    @Test
    void shouldUseJpaAtTheMaximumIntOffsetAndSkipLoadingItemsForAnEmptyPage() {
        PageRequest request = PageRequest.of(Integer.MAX_VALUE, 1, Sort.by("createdAt", "id").ascending());
        when(orders.findByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY, request))
                .thenReturn(new PageImpl<>(List.of(), request, 2));

        assertEquals(new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 1, 2, 2),
                adapter.listOrders(RESTAURANT_ID, OrderStatus.READY, Integer.MAX_VALUE, 1));

        verify(orders).findByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY, request);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void shouldOnlyCountMatchingOrdersWhenALargeOffsetIsOutsideThePageRange() {
        when(orders.countByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY)).thenReturn(3L);

        assertEquals(new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 2, 3, 2),
                adapter.listOrders(RESTAURANT_ID, OrderStatus.READY, Integer.MAX_VALUE, 2));

        verify(orders).countByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void shouldUseTheNativeFilteredWindowWhenALargeOffsetHasResults() {
        when(orders.countByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY)).thenReturn(3_000_000_001L);
        when(orders.findOrderWindow(RESTAURANT_ID, "READY", 3_000_000_000L, 2)).thenReturn(List.of(header(31L, null)));
        List<OrderItemRow> rows = List.of(item(31L, 7L, 2));
        when(orders.findItemsByOrderIds(List.of(31L))).thenReturn(rows);

        var page = adapter.listOrders(RESTAURANT_ID, OrderStatus.READY, 1_500_000_000, 2);

        assertEquals(31L, page.content().getFirst().getId());
        assertEquals(List.of(new OrderItem(7L, 2)), page.content().getFirst().getItems());
        assertEquals(3_000_000_001L, page.totalElements());
        assertEquals(1_500_000_001, page.totalPages());
        var calls = inOrder(orders);
        calls.verify(orders).countByRestaurantIdAndStatus(RESTAURANT_ID, OrderStatus.READY);
        calls.verify(orders).findOrderWindow(RESTAURANT_ID, "READY", 3_000_000_000L, 2);
        calls.verify(orders).findItemsByOrderIds(List.of(31L));
        calls.verifyNoMoreInteractions();
    }

    private OrderEntity header(Long id, Long employeeId) {
        var header = new OrderEntity(CUSTOMER_ID, restaurant, employeeId, CREATED_AT, OrderStatus.READY);
        ReflectionTestUtils.setField(header, "id", id);
        return header;
    }

    @Test
    void shouldRestoreTheLockedOrderAndItsItems() {
        when(orders.findByIdAndRestaurantIdForUpdate(31L, RESTAURANT_ID))
                .thenReturn(java.util.Optional.of(header(31L, 42L)));
        List<OrderItemRow> rows = List.of(item(31L, 7L, 3));
        when(orders.findItemsByOrderIds(List.of(31L))).thenReturn(rows);
        Order order = adapter.findByIdAndRestaurantIdForUpdate(31L, RESTAURANT_ID).orElseThrow();
        assertEquals(31L, order.getId());
        assertEquals(RESTAURANT_ID, order.getRestaurantId());
        assertEquals(CUSTOMER_ID, order.getCustomerId());
        assertEquals(42L, order.getEmployeeId());
        assertEquals(CREATED_AT, order.getCreatedAt());
        assertEquals(OrderStatus.READY, order.getStatus());
        assertEquals(List.of(new OrderItem(7L, 3)), order.getItems());
    }

    @Test
    void shouldSkipItemLookupWhenTheLockedOrderIsMissing() {
        when(orders.findByIdAndRestaurantIdForUpdate(31L, RESTAURANT_ID)).thenReturn(java.util.Optional.empty());
        assertTrue(adapter.findByIdAndRestaurantIdForUpdate(31L, RESTAURANT_ID).isEmpty());
        verify(orders).findByIdAndRestaurantIdForUpdate(31L, RESTAURANT_ID);
        verifyNoMoreInteractions(orders);
    }

    @Test
    void shouldRejectStalePreviousStatusWithoutAddingAnEvent() {
        OrderEntity stored = header(31L, null);
        when(orders.findById(31L)).thenReturn(java.util.Optional.of(stored));
        Order pending = Order.restore(31L, CUSTOMER_ID, RESTAURANT_ID, null, CREATED_AT, OrderStatus.PENDING,
                List.of(new OrderItem(7L, 3)));
        Order assigned = pending.assignTo(42L);
        assertThrows(com.pragma.plazoleta.domain.exception.InvalidOrderStateException.class,
                () -> adapter.updateOrder(assigned, OrderStatus.PENDING));
        assertEquals(OrderStatus.READY, stored.getStatus());
        assertNull(stored.getEmployeeId());
        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldUpdateManagedEntityAndFlushItsTransitionEvent() {
        OrderEntity stored = new OrderEntity(CUSTOMER_ID, restaurant, null, CREATED_AT, OrderStatus.PENDING);
        ReflectionTestUtils.setField(stored, "id", 31L);
        stored.addItem(firstDish, 3);
        when(orders.findById(31L)).thenReturn(java.util.Optional.of(stored));
        Order pending = Order.restore(31L, CUSTOMER_ID, RESTAURANT_ID, null, CREATED_AT, OrderStatus.PENDING,
                List.of(new OrderItem(FIRST_DISH_ID, 3)));

        adapter.updateOrder(pending.assignTo(42L), OrderStatus.PENDING);

        var event = ArgumentCaptor.forClass(OrderOutboxEntity.class);
        var calls = inOrder(orders, entityManager);
        calls.verify(orders).findById(31L);
        calls.verify(entityManager).persist(event.capture());
        calls.verify(orders).flush();
        verifyNoMoreInteractions(orders, entityManager);
        assertEquals(42L, stored.getEmployeeId());
        assertEquals(OrderStatus.IN_PREPARATION, stored.getStatus());
        assertEquals(CREATED_AT, stored.getCreatedAt());
        assertSame(firstDish, stored.getItems().getFirst().getDish());
        assertEquals(3, stored.getItems().getFirst().getQuantity());
        assertEquals(OrderStatus.PENDING, event.getValue().getPreviousStatus());
        assertEquals(OrderStatus.IN_PREPARATION, event.getValue().getNewStatus());
        assertEquals(42L, event.getValue().getEmployeeId());
        assertNull(event.getValue().getPublishedAt());
    }

    private static OrderItemRow item(long orderId, long dishId, int quantity) {
        OrderItemRow row = mock(OrderItemRow.class);
        when(row.getOrderId()).thenReturn(orderId);
        when(row.getDishId()).thenReturn(dishId);
        when(row.getQuantity()).thenReturn(quantity);
        return row;
    }

    private static DataIntegrityViolationException integrityError(int errorCode, String constraint) {
        SQLException cause = new SQLException("Database rejected the insert", "23000", errorCode);
        return new DataIntegrityViolationException("Could not persist order",
                new IllegalStateException(new ConstraintViolationException("Insert failed", cause, constraint)));
    }
}
