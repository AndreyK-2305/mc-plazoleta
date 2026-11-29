package com.pragma.plazoleta.domain.exception;

public class EmployeeProvisioningConflictException extends DomainException {

    public EmployeeProvisioningConflictException() {
        super("Employee provisioning conflicts with an existing account or operation");
    }
}
