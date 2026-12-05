package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class InvalidRestaurantNameException extends DomainException {

    public InvalidRestaurantNameException() {
        super(DomainErrorMessages.RESTAURANT_NAME_MUST_NOT_CONTAIN_ONLY_DIGITS);
    }
}
