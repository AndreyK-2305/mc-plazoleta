package com.pragma.plazoleta.domain.exception;

public class OwnerNotFoundException extends DomainException {

    public OwnerNotFoundException() {
        super("Restaurant owner not found");
    }
}
