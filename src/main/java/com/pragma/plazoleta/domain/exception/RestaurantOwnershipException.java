package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class RestaurantOwnershipException extends DomainException {

    public RestaurantOwnershipException() {
        super(DomainErrorMessages.YOU_DO_NOT_OWN_THIS_RESTAURANT);
    }
}