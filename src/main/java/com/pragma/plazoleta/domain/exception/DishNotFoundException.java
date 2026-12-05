package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class DishNotFoundException extends DomainException {

    public DishNotFoundException() {
        super(DomainErrorMessages.DISH_NOT_FOUND);
    }
}
