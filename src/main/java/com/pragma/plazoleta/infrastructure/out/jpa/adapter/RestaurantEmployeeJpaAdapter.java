package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.EmployeeAssociationConflictException;
import com.pragma.plazoleta.domain.model.RestaurantEmployee;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEmployeeEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantEmployeeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@RequiredArgsConstructor
public class RestaurantEmployeeJpaAdapter implements IRestaurantEmployeePersistencePort {

    private final IRestaurantEmployeeRepository repository;
    private final IRestaurantEmployeeEntityMapper mapper;

    @Override
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void associate(long restaurantId, long employeeId) {
        // The unique index serializes concurrent attempts without changing the existing association.
        repository.insertIfAbsent(restaurantId, employeeId);
        RestaurantEmployee association = repository.findByEmployeeId(employeeId).map(mapper::toDomain).orElseThrow();
        if (association.restaurantId() != restaurantId) {
            throw new EmployeeAssociationConflictException();
        }
    }

    @Override
    public Optional<Long> findRestaurantIdByEmployeeId(Long employeeId) {
        return repository.findRestaurantIdByEmployeeId(employeeId);
    }
}
