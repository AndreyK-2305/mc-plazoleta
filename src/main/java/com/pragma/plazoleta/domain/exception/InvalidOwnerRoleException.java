package com.pragma.plazoleta.domain.exception;

public class InvalidOwnerRoleException extends DomainException {

    public InvalidOwnerRoleException() {
        super("User must have the OWNER role");
    }
}
