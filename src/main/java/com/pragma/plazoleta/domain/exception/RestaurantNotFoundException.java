package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class RestaurantNotFoundException extends DomainException {

    public RestaurantNotFoundException() {
        super(DomainErrorMessages.RESTAURANT_NOT_FOUND);
    }
}