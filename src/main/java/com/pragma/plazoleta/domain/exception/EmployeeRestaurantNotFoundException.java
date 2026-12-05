package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class EmployeeRestaurantNotFoundException extends DomainException {

    public EmployeeRestaurantNotFoundException() {
        super(DomainErrorMessages.EMPLOYEE_IS_NOT_ASSOCIATED_WITH_A_RESTAURANT);
    }
}
