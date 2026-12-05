package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class InvalidOwnerRoleException extends DomainException {

    public InvalidOwnerRoleException() {
        super(DomainErrorMessages.USER_MUST_HAVE_THE_OWNER_ROLE);
    }
}
