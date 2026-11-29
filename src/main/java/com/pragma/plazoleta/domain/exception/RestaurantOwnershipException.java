package com.pragma.plazoleta.domain.exception;

public class RestaurantOwnershipException extends DomainException {

    public RestaurantOwnershipException() {
        super("You do not own this restaurant");
    }
}