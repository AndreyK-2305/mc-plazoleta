package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.exception.RestaurantAlreadyExistsException;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.Restaurant;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RestaurantJpaAdapterTest {

    private static final String NIT = "001234567";

    @Mock
    private IRestaurantRepository repository;

    @Mock
    private IRestaurantEntityMapper mapper;

    @InjectMocks
    private RestaurantJpaAdapter adapter;

    private final Restaurant restaurant = Restaurant.builder()
            .name("Restaurant 24")
            .nit(NIT)
            .address("Main Street")
            .phoneNumber("+573000000000")
            .logoUrl("https://example.com/logo.png")
            .ownerId(42L)
            .build();
    private final RestaurantEntity entity = new RestaurantEntity();

    @Test
    void shouldUseOrderedDatabasePageAndPreserveMetadata() {
        PageRequest expected = PageRequest.of(1, 2, Sort.by("name", "id").ascending());
        List<RestaurantSummary> summaries = List.of(
                new RestaurantSummary(7L, "Bambu", "https://example.com/bambu.png"),
                new RestaurantSummary(8L, "Bambu", "https://example.com/bambu-2.png"));
        when(repository.findAllProjectedBy(expected)).thenReturn(new PageImpl<>(summaries, expected, 7));

        assertEquals(new PaginatedResult<>(summaries, 1, 2, 7, 4), adapter.listRestaurants(1, 2));

        verify(repository).findAllProjectedBy(expected);
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldReturnEmptyWithCorrectMetadataIfLargeOffsetIsOutsideCatalog() {
        when(repository.count()).thenReturn(3L);

        assertEquals(new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 100, 3, 1),
                adapter.listRestaurants(Integer.MAX_VALUE, 100));

        verify(repository).count();
        verifyNoMoreInteractions(repository);
    }

    @Test
    void shouldPassLargeInRangeOffsetToMySqlWithoutTruncating() {
        var summary = new RestaurantSummary(2L, "Bambu", "https://example.com/bambu.png");
        when(repository.count()).thenReturn(3_000_000_001L);
        when(repository.findProjectedWindow(3_000_000_000L, 2)).thenReturn(List.of(summary));

        assertEquals(new PaginatedResult<>(List.of(summary), 1_500_000_000, 2, 3_000_000_001L, 1_500_000_001),
                adapter.listRestaurants(1_500_000_000, 2));
    }

    @Test
    void shouldMapAndFlushRestaurant() {
        when(mapper.toEntity(restaurant)).thenReturn(entity);

        adapter.saveRestaurant(restaurant);

        verify(mapper).toEntity(restaurant);
        verify(repository).saveAndFlush(entity);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReturnWhetherNitExists(boolean exists) {
        when(repository.existsByNit(NIT)).thenReturn(exists);

        assertEquals(exists, adapter.existsByNit(NIT));
        verify(repository).existsByNit(NIT);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldReturnWhetherRestaurantIdExists(boolean exists) {
        when(repository.existsById(42L)).thenReturn(exists);

        assertEquals(exists, adapter.existsById(42L));
        verify(repository).existsById(42L);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldDelegateRestaurantOwnerLookup(boolean matches) {
        when(repository.existsByIdAndOwnerId(42L, 11L)).thenReturn(matches);

        assertEquals(matches, adapter.existsByIdAndOwnerId(42L, 11L));
        verify(repository).existsByIdAndOwnerId(42L, 11L);
    }

    @ParameterizedTest
    @ValueSource(strings = {"uk_restaurants_nit", "restaurants.uk_restaurants_nit"})
    void shouldTranslateDuplicateNit(String constraintName) {
        when(mapper.toEntity(restaurant)).thenReturn(entity);
        when(repository.saveAndFlush(entity)).thenThrow(integrityError(1062, constraintName));

        assertThrows(RestaurantAlreadyExistsException.class, () -> adapter.saveRestaurant(restaurant));
    }

    @ParameterizedTest
    @CsvSource(nullValues = "NULL", value = {
            "1062, PRIMARY",
            "1062, uk_another_column",
            "1062, NULL",
            "1048, uk_restaurants_nit"
    })
    void shouldPropagateOtherIntegrityViolations(int errorCode, String constraintName) {
        DataIntegrityViolationException failure = integrityError(errorCode, constraintName);
        when(mapper.toEntity(restaurant)).thenReturn(entity);
        when(repository.saveAndFlush(entity)).thenThrow(failure);

        assertSame(failure, assertThrows(DataIntegrityViolationException.class,
                () -> adapter.saveRestaurant(restaurant)));
    }

    private DataIntegrityViolationException integrityError(int errorCode, String constraintName) {
        SQLException sqlException = new SQLException("Database rejected the insert", "23000", errorCode);
        ConstraintViolationException violation = new ConstraintViolationException(
                "Insert failed", sqlException, constraintName);
        return new DataIntegrityViolationException("Could not persist restaurant", new IllegalStateException(violation));
    }
}
