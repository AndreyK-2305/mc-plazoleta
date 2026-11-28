package com.pragma.plazoleta.domain.exception;

public class RestaurantNotFoundException extends DomainException {

    public RestaurantNotFoundException() {
        super("Restaurant not found");
    }
}