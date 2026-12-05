package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class DishRestaurantMismatchException extends DomainException {

    public DishRestaurantMismatchException() {
        super(DomainErrorMessages.ALL_DISHES_MUST_BELONG_TO_THE_SELECTED_RESTAURANT);
    }
}
