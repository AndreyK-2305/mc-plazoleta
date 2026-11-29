package com.pragma.plazoleta.infrastructure.out.feign.dto;

import com.pragma.plazoleta.domain.model.EmployeeRegistration;

public record InternalEmployeeRequest(long restaurantId, String name, String lastName, String documentNumber,
                                      String phoneNumber, String email, long roleId, String password) {

    public InternalEmployeeRequest(long restaurantId, EmployeeRegistration employee) {
        this(restaurantId, employee.name(), employee.lastName(), employee.documentNumber(), employee.phoneNumber(),
                employee.email(), employee.roleId(), employee.password());
    }

    @Override
    public String toString() {
        return "InternalEmployeeRequest[redacted]";
    }
}
