package com.pragma.plazoleta.domain.exception;

public class ActiveOrderAlreadyExistsException extends DomainException {

    public ActiveOrderAlreadyExistsException() {
        super("Customer already has an active order");
    }
}
