package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class InvalidDishPriceException extends DomainException {
    public InvalidDishPriceException() {
        super(DomainErrorMessages.INVALID_PRICE);
    }
}
