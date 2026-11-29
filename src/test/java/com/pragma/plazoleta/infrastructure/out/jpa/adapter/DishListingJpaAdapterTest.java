package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DishListingJpaAdapterTest {

    @Mock
    private IDishRepository dishRepository;

    @Mock
    private IDishEntityMapper dishEntityMapper;

    @Mock
    private IRestaurantRepository restaurantRepository;

    @Mock
    private ICategoryRepository categoryRepository;

    @InjectMocks
    private DishJpaAdapter adapter;

    private final DishSummary dish = new DishSummary(
            7L,
            "Hamburger",
            15000,
            "Classic hamburger",
            "https://example.com/hamburger.png",
            2L
    );

    @Test
    void shouldCreateOrderedPageWithoutCategory() {

        PageRequest request = PageRequest.of(
                0,
                10,
                Sort.by("id").ascending()
        );

        when(dishRepository.findActiveDishes(1L, null, request))
                .thenReturn(new PageImpl<>(List.of(dish), request, 1));

        PaginatedResult<DishSummary> result =
                adapter.listDishes(1L, null, 0, 10);

        assertEquals(List.of(dish), result.content());
        assertEquals(0, result.page());
        assertEquals(10, result.size());
        assertEquals(1, result.totalElements());
        assertEquals(1, result.totalPages());

        verify(dishRepository).findActiveDishes(1L, null, request);

        verifyNoInteractions(
                dishEntityMapper,
                restaurantRepository,
                categoryRepository
        );
    }

    @Test
    void shouldPassCategoryAndPreservePaginationMetadata() {

        PageRequest request = PageRequest.of(
                1,
                2,
                Sort.by("id").ascending()
        );

        when(dishRepository.findActiveDishes(1L, 2L, request))
                .thenReturn(new PageImpl<>(List.of(dish), request, 3));

        PaginatedResult<DishSummary> result =
                adapter.listDishes(1L, 2L, 1, 2);

        assertEquals(List.of(dish), result.content());
        assertEquals(1, result.page());
        assertEquals(2, result.size());
        assertEquals(3, result.totalElements());
        assertEquals(2, result.totalPages());

        verify(dishRepository).findActiveDishes(1L, 2L, request);
    }

    @Test
    void shouldPreserveEmptyPageAndCatalogTotals() {

        PageRequest request = PageRequest.of(
                5,
                10,
                Sort.by("id").ascending()
        );

        when(dishRepository.findActiveDishes(1L, null, request))
                .thenReturn(new PageImpl<>(List.of(), request, 3));

        PaginatedResult<DishSummary> result =
                adapter.listDishes(1L, null, 5, 10);

        assertTrue(result.content().isEmpty());
        assertEquals(5, result.page());
        assertEquals(10, result.size());
        assertEquals(3, result.totalElements());
        assertEquals(1, result.totalPages());
    }

    @Test
    void shouldUseJpaWhenOffsetEqualsIntegerMaxValue() {
        PageRequest request = PageRequest.of(Integer.MAX_VALUE, 1, Sort.by("id").ascending());
        when(dishRepository.findActiveDishes(1L, 2L, request))
                .thenReturn(new PageImpl<>(List.of(), request, 3));

        assertEquals(new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 1, 3, 3),
                adapter.listDishes(1L, 2L, Integer.MAX_VALUE, 1));

        verify(dishRepository).findActiveDishes(1L, 2L, request);
        verifyNoMoreInteractions(dishRepository);
    }

    @Test
    void shouldSkipNativeWindowWhenLargeOffsetExceedsFilteredTotal() {
        when(dishRepository.countActiveDishes(1L, 2L)).thenReturn(3L);

        assertEquals(new PaginatedResult<>(List.of(), Integer.MAX_VALUE, 2, 3, 2),
                adapter.listDishes(1L, 2L, Integer.MAX_VALUE, 2));

        verify(dishRepository).countActiveDishes(1L, 2L);
        verifyNoMoreInteractions(dishRepository);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = 2L)
    void shouldUseNativeWindowWithSameFiltersWhenLargeOffsetHasResults(Long categoryId) {
        when(dishRepository.countActiveDishes(1L, categoryId)).thenReturn(3_000_000_001L);
        when(dishRepository.findActiveDishWindow(1L, categoryId, 3_000_000_000L, 2)).thenReturn(List.of(dish));

        assertEquals(new PaginatedResult<>(List.of(dish), 1_500_000_000, 2, 3_000_000_001L, 1_500_000_001),
                adapter.listDishes(1L, categoryId, 1_500_000_000, 2));

        verify(dishRepository).countActiveDishes(1L, categoryId);
        verify(dishRepository).findActiveDishWindow(1L, categoryId, 3_000_000_000L, 2);
        verifyNoMoreInteractions(dishRepository);
    }
}
