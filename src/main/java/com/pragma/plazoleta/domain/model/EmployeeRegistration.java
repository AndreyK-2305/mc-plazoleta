package com.pragma.plazoleta.domain.model;

public record EmployeeRegistration(String name, String lastName, String documentNumber, String phoneNumber,
                                   String email, long roleId, String password) {

    @Override
    public String toString() {
        return "EmployeeRegistration[redacted]";
    }
}
