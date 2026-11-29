package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import com.pragma.plazoleta.domain.model.DishSummary;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface IDishRepository
        extends JpaRepository<DishEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DishEntity> findForUpdateById(Long id);

    @Query("""
        SELECT new com.pragma.plazoleta.domain.model.DishSummary(
            d.id,
            d.name,
            d.price,
            d.description,
            d.imageUrl,
            d.category.id
        )
        FROM DishEntity d
        WHERE d.restaurant.id = :restaurantId
        AND d.active = true
        AND (:categoryId IS NULL OR d.category.id = :categoryId)
        """)
    Page<DishSummary> findActiveDishes(
            @Param("restaurantId") Long restaurantId,
            @Param("categoryId") Long categoryId,
            Pageable pageable
    );
}
