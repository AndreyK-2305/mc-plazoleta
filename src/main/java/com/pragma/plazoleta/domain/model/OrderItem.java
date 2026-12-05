package com.pragma.plazoleta.domain.model;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
import com.pragma.plazoleta.domain.exception.InvalidOrderException;

public record OrderItem(Long dishId, Integer quantity) {

    public OrderItem {
        if (dishId == null || dishId <= 0) {
            throw new InvalidOrderException(DomainErrorMessages.DISH_ID_MUST_BE_POSITIVE);
        }
        if (quantity == null || quantity <= 0) {
            throw new InvalidOrderException(DomainErrorMessages.DISH_QUANTITY_MUST_BE_POSITIVE);
        }
    }
}
