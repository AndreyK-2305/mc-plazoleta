package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class InactiveDishException extends DomainException {

    public InactiveDishException() {
        super(DomainErrorMessages.ORDER_CONTAINS_AN_INACTIVE_DISH);
    }
}
