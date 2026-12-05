package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class OrderNotFoundException extends DomainException {

    public OrderNotFoundException() {
        super(DomainErrorMessages.ORDER_NOT_FOUND);
    }
}