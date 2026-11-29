package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IRestaurantRepository extends JpaRepository<RestaurantEntity, Long> {

    Page<RestaurantSummary> findAllProjectedBy(Pageable pageable);

    @Query(value = """
            SELECT id, name, logo_url
            FROM restaurants
            ORDER BY name ASC, id ASC
            LIMIT :size OFFSET :offset
            """, nativeQuery = true)
    List<RestaurantSummary> findProjectedWindow(long offset, int size);

    boolean existsByNit(String nit);
    boolean existsByIdAndOwnerId(Long restaurantId, Long ownerId);
}
