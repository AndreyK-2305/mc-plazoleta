package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.infrastructure.constants.PersistenceConstants;
import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static com.pragma.plazoleta.infrastructure.constants.PersistenceConstants.NIT_UNIQUE_CONSTRAINT;

@RequiredArgsConstructor
public class RestaurantJpaAdapter implements IRestaurantPersistencePort {

    private final IRestaurantRepository restaurantRepository;
    private final IRestaurantEntityMapper restaurantEntityMapper;

    @Override
    @Transactional(readOnly = true)
    public PaginatedResult<RestaurantSummary> listRestaurants(int page, int size) {
        PageRequest request = PageRequest.of(page, size, Sort.by("name").ascending().and(Sort.by("id").ascending()));
        Page<RestaurantSummary> result = request.getOffset() <= Integer.MAX_VALUE
                ? restaurantRepository.findAllProjectedBy(request)
                : findWithLargeOffset(request);
        return new PaginatedResult<>(
                result.getContent(), result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    private Page<RestaurantSummary> findWithLargeOffset(PageRequest request) {
        // JPA's setFirstResult takes an int. MySQL accepts the full offset.
        long total = restaurantRepository.count();
        long offset = request.getOffset();
        List<RestaurantSummary> content = offset < total
                ? restaurantRepository.findProjectedWindow(offset, request.getPageSize())
                : List.of();
        return new PageImpl<>(content, request, total);
    }

    @Override
    public boolean existsByNit(String nit) {
        return restaurantRepository.existsByNit(nit);
    }

    @Override
    public void saveRestaurant(Restaurant restaurant) {
        RestaurantEntity entity = restaurantEntityMapper.toEntity(restaurant);

        try {
            restaurantRepository.saveAndFlush(entity);
        } catch (DataIntegrityViolationException exception) {
            if (isDuplicateNit(exception)) {
                throw new RestaurantAlreadyExistsException();
            }
            throw exception;
        }
    }

    @Override
    public boolean existsById(Long id) {
        return restaurantRepository.existsById(id);
    }

    @Override
    public boolean existsByIdAndOwnerId(
            Long restaurantId,
            Long ownerId
    ) {
        return restaurantRepository.existsByIdAndOwnerId(
                restaurantId,
                ownerId
        );
    }

    private boolean isDuplicateNit(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && violation.getErrorCode() == PersistenceConstants.MYSQL_DUPLICATE_KEY) {
                String constraintName = violation.getConstraintName();
                // MySQL may qualify the unique index name with the table name.
                return NIT_UNIQUE_CONSTRAINT.equals(constraintName)
                        || ("restaurants." + NIT_UNIQUE_CONSTRAINT).equals(constraintName);
            }
        }
        return false;
    }
}
