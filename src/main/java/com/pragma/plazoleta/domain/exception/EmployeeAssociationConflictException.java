package com.pragma.plazoleta.domain.exception;

public class EmployeeAssociationConflictException extends DomainException {

    public EmployeeAssociationConflictException() {
        super("Employee already belongs to a different restaurant");
    }
}
