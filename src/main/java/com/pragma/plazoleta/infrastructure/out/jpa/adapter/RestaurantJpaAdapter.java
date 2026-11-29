package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;

import static com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity.NIT_UNIQUE_CONSTRAINT;

@RequiredArgsConstructor
public class RestaurantJpaAdapter implements IRestaurantPersistencePort {

    private static final int MYSQL_DUPLICATE_KEY = 1062;

    private final IRestaurantRepository restaurantRepository;
    private final IRestaurantEntityMapper restaurantEntityMapper;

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
                    && violation.getErrorCode() == MYSQL_DUPLICATE_KEY) {
                String constraintName = violation.getConstraintName();
                // MySQL may qualify the unique index name with the table name.
                return NIT_UNIQUE_CONSTRAINT.equals(constraintName)
                        || ("restaurants." + NIT_UNIQUE_CONSTRAINT).equals(constraintName);
            }
        }
        return false;
    }
}
