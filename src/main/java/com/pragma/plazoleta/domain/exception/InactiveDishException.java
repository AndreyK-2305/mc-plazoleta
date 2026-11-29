package com.pragma.plazoleta.domain.exception;

public class InactiveDishException extends DomainException {

    public InactiveDishException() {
        super("Order contains an inactive dish");
    }
}
