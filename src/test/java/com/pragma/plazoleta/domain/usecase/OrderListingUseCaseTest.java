package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.exception.EmployeeRestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidOrderListingException;
import com.pragma.plazoleta.domain.exception.InvalidPaginationException;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderListingUseCaseTest {

    @Mock private IOrderPersistencePort orders;
    @Mock private IRestaurantPersistencePort restaurants;
    @Mock private IDishPersistencePort dishes;
    @Mock private IRestaurantEmployeePersistencePort associations;
    @Mock private IDeliveryPinPort deliveryPinPort;

    @Mock
    private ITraceabilityOutboxPort traceabilityOutbox;

    private OrderUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new OrderUseCase(
                orders,
                restaurants,
                dishes,
                associations,
                Clock.systemUTC(),
                deliveryPinPort,
                traceabilityOutbox
        );
    }
    @Test
    void shouldQueryOrdersUsingTheAssociatedRestaurant() {
        PaginatedResult<Order> expected = new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 100, 2, 1);
        when(associations.findRestaurantIdByEmployeeId(9L)).thenReturn(Optional.of(2L));
        when(orders.listOrders(2L, OrderStatus.READY, Integer.MAX_VALUE, 100)).thenReturn(expected);

        assertSame(expected, useCase.listOrders(9L, OrderStatus.READY, Integer.MAX_VALUE, 100));

        var calls = inOrder(associations, orders);
        calls.verify(associations).findRestaurantIdByEmployeeId(9L);
        calls.verify(orders).listOrders(2L, OrderStatus.READY, Integer.MAX_VALUE, 100);
        calls.verifyNoMoreInteractions();
        verifyNoInteractions(restaurants, dishes);
    }

    @Test
    void shouldRejectEmployeesWithoutAssociationWithoutLoadingOrders() {
        when(associations.findRestaurantIdByEmployeeId(9L)).thenReturn(Optional.empty());

        assertThrows(EmployeeRestaurantNotFoundException.class,
                () -> useCase.listOrders(9L, OrderStatus.PENDING, 0, 10));

        verifyNoInteractions(orders, restaurants, dishes);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = {0, -1})
    void shouldRejectInvalidEmployeeBeforeAnyQuery(Long employeeId) {
        assertThrows(InvalidOrderListingException.class, () -> useCase.listOrders(employeeId, OrderStatus.PENDING, 0, 10));

        verifyNoInteractions(associations, orders, restaurants, dishes);
    }

    @Test
    void shouldRejectMissingStatusBeforeAnyQuery() {
        assertThrows(InvalidOrderListingException.class, () -> useCase.listOrders(9L, null, 0, 10));

        verifyNoInteractions(associations, orders, restaurants, dishes);
    }

    @ParameterizedTest
    @CsvSource({"-1,10", "0,0", "0,-1", "0,101"})
    void shouldRejectInvalidPaginationBeforeAnyQuery(int page, int size) {
        assertThrows(InvalidPaginationException.class, () -> useCase.listOrders(9L, OrderStatus.PENDING, page, size));

        verifyNoInteractions(associations, orders, restaurants, dishes);
    }
}
