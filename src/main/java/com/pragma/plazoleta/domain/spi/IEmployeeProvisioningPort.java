package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.EmployeeRegistration;

import java.util.UUID;

public interface IEmployeeProvisioningPort {

    long createDisabledEmployee(long restaurantId, UUID operationId, EmployeeRegistration employee);

    void activateEmployee(long restaurantId, long employeeId, UUID operationId);
}
