package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class OrderEmployeeMismatchException
        extends DomainException {

    public OrderEmployeeMismatchException() {
        super(DomainErrorMessages.ORDER_IS_NOT_ASSIGNED_TO_THE_AUTHENTICATED_EMPLOYEE);
    }
}