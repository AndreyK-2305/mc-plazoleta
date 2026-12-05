package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class OwnerNotFoundException extends DomainException {

    public OwnerNotFoundException() {
        super(DomainErrorMessages.RESTAURANT_OWNER_NOT_FOUND);
    }
}
