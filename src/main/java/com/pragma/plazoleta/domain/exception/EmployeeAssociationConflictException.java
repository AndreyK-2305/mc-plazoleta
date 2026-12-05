package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class EmployeeAssociationConflictException extends DomainException {

    public EmployeeAssociationConflictException() {
        super(DomainErrorMessages.EMPLOYEE_ALREADY_BELONGS_TO_A_DIFFERENT_RESTAURANT);
    }
}
