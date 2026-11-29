package com.pragma.plazoleta.domain.exception;

public class OrderNotFoundException extends DomainException {

    public OrderNotFoundException() {
        super("Order not found");
    }
}