package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

@RequiredArgsConstructor
public class DishJpaAdapter implements IDishPersistencePort {

    private final IDishRepository dishRepository;
    private final IDishEntityMapper dishEntityMapper;
    private final IRestaurantRepository restaurantRepository;
    private final ICategoryRepository categoryRepository;

    @Override
    @Transactional
    public void saveDish(Dish dish) {

        DishEntity entity = dishEntityMapper.toEntity(dish);

        entity.setRestaurant(
                restaurantRepository.getReferenceById(
                        dish.getRestaurantId()
                )
        );

        entity.setCategory(
                categoryRepository.getReferenceById(
                        dish.getCategoryId()
                )
        );

        dishRepository.save(entity);
    }

    @Override
    @Transactional
    public Optional<Dish> findById(Long id) {
        return dishRepository.findForUpdateById(id).map(dishEntityMapper::toDish);
    }

    @Override
    @Transactional
    public void updateDishStatus(Dish dish) {
        DishEntity entity = dishRepository.findById(dish.getId()).orElseThrow(DishNotFoundException::new);
        entity.setActive(dish.isActive());
    }

    @Override
    @Transactional
    public void updateDish(Dish dish) {
        DishEntity entity = dishRepository.findById(dish.getId()).orElseThrow(DishNotFoundException::new);
        entity.setPrice(dish.getPrice());
        entity.setDescription(dish.getDescription());
    }
}
