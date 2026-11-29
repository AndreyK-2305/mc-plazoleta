package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.dto.request.DishUpdateRequestDto;
import com.pragma.plazoleta.application.handler.IDishHandler;
import com.pragma.plazoleta.application.mapper.IDishRequestMapper;
import com.pragma.plazoleta.domain.api.IDishServicePort;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class DishHandler implements IDishHandler {

    private final IDishServicePort dishServicePort;
    private final IDishRequestMapper dishRequestMapper;

    @Override
    public void createDish(
            DishRequestDto dishRequestDto,
            Long ownerId
    ) {
        dishServicePort.createDish(
                dishRequestMapper.toDish(dishRequestDto),
                ownerId
        );
    }

    @Override
    @Transactional
    public void updateDishStatus(Long id, boolean active, Long ownerId) {
        dishServicePort.updateDishStatus(id, active, ownerId);
    }

    @Override
    @Transactional
    public void updateDish(
            Long id,
            DishUpdateRequestDto request,
            Long ownerId
    ) {
        dishServicePort.updateDish(
                id,
                request.getPrice(),
                request.getDescription(),
                ownerId
        );
    }
}
