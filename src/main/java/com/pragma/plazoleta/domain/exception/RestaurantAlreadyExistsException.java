package com.pragma.plazoleta.domain.exception;

public class RestaurantAlreadyExistsException extends DomainException {

    public RestaurantAlreadyExistsException() {
        super("A restaurant with this NIT already exists");
    }
}
