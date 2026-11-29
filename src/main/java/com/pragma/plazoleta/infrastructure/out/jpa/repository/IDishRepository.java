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

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface IDishRepository
        extends JpaRepository<DishEntity, Long> {

    String ACTIVE_DISH_FILTER = """
            FROM dishes d
            WHERE d.restaurant_id = :restaurantId
              AND d.active = true
              AND (:categoryId IS NULL OR d.category_id = :categoryId)
            """;

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DishEntity> findForUpdateById(Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT d FROM DishEntity d WHERE d.id IN :ids ORDER BY d.id ASC")
    List<DishEntity> findAllForUpdateByIdIn(@Param("ids") Collection<Long> ids);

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

    @Query(value = "SELECT COUNT(*) " + ACTIVE_DISH_FILTER, nativeQuery = true)
    long countActiveDishes(@Param("restaurantId") Long restaurantId, @Param("categoryId") Long categoryId);

    @Query(value = """
            SELECT d.id, d.name, d.price, d.description, d.image_url, d.category_id
            """ + ACTIVE_DISH_FILTER + """
            ORDER BY d.id ASC
            LIMIT :size OFFSET :offset
            """, nativeQuery = true)
    List<DishSummary> findActiveDishWindow(
            @Param("restaurantId") Long restaurantId,
            @Param("categoryId") Long categoryId,
            @Param("offset") long offset,
            @Param("size") int size
    );
}
