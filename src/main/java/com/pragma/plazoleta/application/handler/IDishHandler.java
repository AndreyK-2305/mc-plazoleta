package com.pragma.plazoleta.application.handler;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.dto.request.DishUpdateRequestDto;

public interface IDishHandler {

    void createDish(
            DishRequestDto dishRequestDto,
            Long ownerId
    );

    void updateDishStatus(Long id, boolean active, Long ownerId);

    void updateDish(
            Long id,
            DishUpdateRequestDto request,
            Long ownerId
    );
}