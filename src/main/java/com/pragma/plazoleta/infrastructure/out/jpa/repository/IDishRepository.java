package com.pragma.plazoleta.infrastructure.out.jpa.repository;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface IDishRepository
        extends JpaRepository<DishEntity, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<DishEntity> findForUpdateById(Long id);
}
