package com.pragma.plazoleta.domain.exception;

public class InvalidDishPriceException extends DomainException {
    public InvalidDishPriceException() {
        super("Invalid Price");
    }
}
