package com.pragma.plazoleta.domain.exception;

public class DishNotFoundException extends DomainException {

    public DishNotFoundException() {
        super("Dish not found");
    }
}
