package com.pragma.plazoleta.domain.exception;

public class EmployeeRestaurantNotFoundException extends DomainException {

    public EmployeeRestaurantNotFoundException() {
        super("Employee is not associated with a restaurant");
    }
}
