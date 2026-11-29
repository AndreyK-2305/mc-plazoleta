package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.ActiveOrderAlreadyExistsException;
import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.exception.DishRestaurantMismatchException;
import com.pragma.plazoleta.domain.exception.InactiveDishException;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public class OrderUseCase implements IOrderServicePort {

    private final IOrderPersistencePort orderPersistencePort;
    private final IRestaurantPersistencePort restaurantPersistencePort;
    private final IDishPersistencePort dishPersistencePort;
    private final Clock clock;

    public OrderUseCase(IOrderPersistencePort orderPersistencePort, IRestaurantPersistencePort restaurantPersistencePort,
                        IDishPersistencePort dishPersistencePort, Clock clock) {
        this.orderPersistencePort = orderPersistencePort;
        this.restaurantPersistencePort = restaurantPersistencePort;
        this.dishPersistencePort = dishPersistencePort;
        this.clock = clock;
    }

    @Override
    public Long createOrder(Long customerId, Long restaurantId, List<OrderItem> items) {
        Order.validateRequest(customerId, restaurantId, items);
        List<OrderItem> requestedItems = List.copyOf(items);

        if (orderPersistencePort.existsActiveOrderByCustomerId(customerId)) {
            throw new ActiveOrderAlreadyExistsException();
        }
        if (!restaurantPersistencePort.existsById(restaurantId)) {
            throw new RestaurantNotFoundException();
        }

        validateDishes(restaurantId, requestedItems);
        Order order = Order.create(customerId, restaurantId, clock.instant(), requestedItems);
        return orderPersistencePort.saveOrder(order);
    }

    private void validateDishes(Long restaurantId, List<OrderItem> items) {
        List<Long> dishIds = items.stream().map(OrderItem::dishId).toList();
        Map<Long, Dish> dishes = dishPersistencePort.findAllByIds(dishIds).stream()
                .collect(Collectors.toMap(Dish::getId, Function.identity()));

        if (!dishes.keySet().containsAll(dishIds)) {
            throw new DishNotFoundException();
        }
        for (Long dishId : dishIds) {
            Dish dish = dishes.get(dishId);
            if (!restaurantId.equals(dish.getRestaurantId())) {
                throw new DishRestaurantMismatchException();
            }
            if (!dish.isActive()) {
                throw new InactiveDishException();
            }
        }
    }
}
