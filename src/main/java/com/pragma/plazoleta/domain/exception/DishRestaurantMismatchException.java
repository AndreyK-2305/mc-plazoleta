package com.pragma.plazoleta.domain.exception;

public class DishRestaurantMismatchException extends DomainException {

    public DishRestaurantMismatchException() {
        super("All dishes must belong to the selected restaurant");
    }
}
