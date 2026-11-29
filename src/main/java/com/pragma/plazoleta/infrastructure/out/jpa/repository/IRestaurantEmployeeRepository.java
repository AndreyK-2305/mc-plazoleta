package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEmployeeEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface IRestaurantEmployeeRepository extends JpaRepository<RestaurantEmployeeEntity, Long> {

    @Modifying
    @Query(value = """
            INSERT INTO restaurant_employees (restaurant_id, employee_id)
            VALUES (:restaurantId, :employeeId)
            ON DUPLICATE KEY UPDATE employee_id = restaurant_employees.employee_id
            """, nativeQuery = true)
    void insertIfAbsent(long restaurantId, long employeeId);

    Optional<RestaurantEmployeeEntity> findByEmployeeId(long employeeId);

    @Query("SELECT association.restaurant.id FROM RestaurantEmployeeEntity association WHERE association.employeeId = :employeeId")
    Optional<Long> findRestaurantIdByEmployeeId(Long employeeId);
}
