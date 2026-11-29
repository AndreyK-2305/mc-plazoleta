package com.pragma.plazoleta.domain.api;

import com.pragma.plazoleta.domain.model.EmployeeRegistration;

import java.util.UUID;

public interface IEmployeeServicePort {

    long provisionEmployee(long restaurantId, long ownerId, UUID operationId, EmployeeRegistration employee);
}
