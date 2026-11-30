package com.pragma.plazoleta.domain.exception;

public class OrderEmployeeMismatchException
        extends DomainException {

    public OrderEmployeeMismatchException() {
        super("Order is not assigned to the authenticated employee");
    }
}