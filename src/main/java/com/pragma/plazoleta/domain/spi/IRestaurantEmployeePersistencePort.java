package com.pragma.plazoleta.domain.spi;

public interface IRestaurantEmployeePersistencePort {

    /**
     * Commits the association before returning. Repeating the same association is safe.
     */
    void associate(long restaurantId, long employeeId);
}
