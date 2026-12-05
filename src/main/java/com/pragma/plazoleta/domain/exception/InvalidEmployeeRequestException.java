package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class InvalidEmployeeRequestException extends DomainException {

    public InvalidEmployeeRequestException() {
        super(DomainErrorMessages.INVALID_EMPLOYEE_DATA_OR_EMPLOYEE_ROLE_ID);
    }
}
