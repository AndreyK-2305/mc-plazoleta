package com.pragma.plazoleta.domain.exception;

import com.pragma.plazoleta.domain.constants.DomainErrorMessages;
public class EmployeeProvisioningConflictException extends DomainException {

    public EmployeeProvisioningConflictException() {
        super(DomainErrorMessages.EMPLOYEE_PROVISIONING_CONFLICTS_WITH_AN_EXISTING_ACCOUNT_OR);
    }
}
