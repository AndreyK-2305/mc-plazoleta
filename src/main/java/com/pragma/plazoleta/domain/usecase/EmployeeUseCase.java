package com.pragma.plazoleta.domain.usecase;

import com.pragma.plazoleta.domain.api.IEmployeeServicePort;
import com.pragma.plazoleta.domain.exception.RestaurantNotFoundException;
import com.pragma.plazoleta.domain.exception.RestaurantOwnershipException;
import com.pragma.plazoleta.domain.model.EmployeeRegistration;
import com.pragma.plazoleta.domain.spi.IEmployeeProvisioningPort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;

import java.util.UUID;

public class EmployeeUseCase implements IEmployeeServicePort {

    private final IRestaurantPersistencePort restaurants;
    private final IEmployeeProvisioningPort users;
    private final IRestaurantEmployeePersistencePort associations;

    public EmployeeUseCase(IRestaurantPersistencePort restaurants, IEmployeeProvisioningPort users,
                           IRestaurantEmployeePersistencePort associations) {
        this.restaurants = restaurants;
        this.users = users;
        this.associations = associations;
    }

    @Override
    public long provisionEmployee(long restaurantId, long ownerId, UUID operationId, EmployeeRegistration employee) {
        if (!restaurants.existsById(restaurantId)) {
            throw new RestaurantNotFoundException();
        }
        if (!restaurants.existsByIdAndOwnerId(restaurantId, ownerId)) {
            throw new RestaurantOwnershipException();
        }

        long employeeId = users.createDisabledEmployee(restaurantId, operationId, employee);
        associations.associate(restaurantId, employeeId);
        users.activateEmployee(restaurantId, employeeId, operationId);
        return employeeId;
    }
}
