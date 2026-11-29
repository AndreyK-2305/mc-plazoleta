package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.DishNotFoundException;
import com.pragma.plazoleta.domain.model.Dish;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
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
    @Transactional(propagation = Propagation.MANDATORY)
    public List<Dish> findAllByIds(Collection<Long> dishIds) {
        return dishRepository.findAllForUpdateByIdIn(dishIds).stream().map(dishEntityMapper::toDish).toList();
    }

    @Override
    @Transactional
    public void updateDishStatus(Dish dish) {
        DishEntity entity = dishRepository.findById(dish.getId()).orElseThrow(DishNotFoundException::new);
        entity.setActive(dish.isActive());
    }

    @Override
    @Transactional(readOnly = true)
    public PaginatedResult<DishSummary> listDishes(
            Long restaurantId,
            Long categoryId,
            int page,
            int size
    ) {
        PageRequest request = PageRequest.of(
                page,
                size,
                Sort.by("id").ascending()
        );

        Page<DishSummary> result = request.getOffset() <= Integer.MAX_VALUE
                ? dishRepository.findActiveDishes(restaurantId, categoryId, request)
                : findWithLargeOffset(restaurantId, categoryId, request);

        return new PaginatedResult<>(
                result.getContent(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements(),
                result.getTotalPages()
        );
    }

    private Page<DishSummary> findWithLargeOffset(Long restaurantId, Long categoryId, PageRequest request) {
        // JPA's setFirstResult takes an int. MySQL accepts the full offset.
        long total = dishRepository.countActiveDishes(restaurantId, categoryId);
        long offset = request.getOffset();
        List<DishSummary> content = offset < total
                ? dishRepository.findActiveDishWindow(restaurantId, categoryId, offset, request.getPageSize())
                : List.of();
        return new PageImpl<>(content, request, total);
    }

    @Override
    @Transactional
    public void updateDish(Dish dish) {
        DishEntity entity = dishRepository.findById(dish.getId()).orElseThrow(DishNotFoundException::new);
        entity.setPrice(dish.getPrice());
        entity.setDescription(dish.getDescription());
    }
}
