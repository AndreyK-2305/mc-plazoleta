package com.pragma.plazoleta.domain.spi;

public interface IUserEmailPort {

    String getCustomerEmail(Long customerId);

    String getEmployeeEmail(Long employeeId);
}