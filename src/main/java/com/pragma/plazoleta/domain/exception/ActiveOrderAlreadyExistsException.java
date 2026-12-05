package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class ActiveOrderAlreadyExistsException extends DomainException {

    public ActiveOrderAlreadyExistsException() {
        super(DomainErrorMessages.CUSTOMER_ALREADY_HAS_AN_ACTIVE_ORDER);
    }
}
