package com.pragma.plazoleta.application.handler;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.dto.request.DishUpdateRequestDto;
import com.pragma.plazoleta.application.dto.response.DishSummaryResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;

public interface IDishHandler {

    void createDish(
            DishRequestDto dishRequestDto,
            Long ownerId
    );

    void updateDishStatus(
            Long id,
            boolean active,
            Long ownerId
    );

    void updateDish(
            Long id,
            DishUpdateRequestDto request,
            Long ownerId
    );

    PaginatedResponseDto<DishSummaryResponseDto> listDishes(
            Long restaurantId,
            Long categoryId,
            int page,
            int size
    );
}