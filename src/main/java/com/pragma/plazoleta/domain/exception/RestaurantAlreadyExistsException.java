package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class RestaurantAlreadyExistsException extends DomainException {

    public RestaurantAlreadyExistsException() {
        super(DomainErrorMessages.A_RESTAURANT_WITH_THIS_NIT_ALREADY_EXISTS);
    }
}
