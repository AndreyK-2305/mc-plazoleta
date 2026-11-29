package com.pragma.plazoleta.domain.exception;

public class InvalidEmployeeRequestException extends DomainException {

    public InvalidEmployeeRequestException() {
        super("Invalid employee data or EMPLOYEE role ID");
    }
}
