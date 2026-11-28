package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.CategoryEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryInitializerTest {

    @Mock
    private ICategoryRepository repository;

    @InjectMocks
    private CategoryInitializer initializer;

    @Test
    void shouldFillMissingCatalogEntriesAndPreserveExistingOnSuccessiveRuns() {
        CategoryEntity existing = new CategoryEntity(51L, "FAST_FOOD", "Existing fast food description");
        Map<String, CategoryEntity> catalog = new HashMap<>();
        catalog.put(existing.getName(), existing);
        when(repository.existsByName(anyString())).thenAnswer(call -> catalog.containsKey(call.getArgument(0)));
        when(repository.save(any(CategoryEntity.class))).thenAnswer(call -> {
            CategoryEntity category = call.getArgument(0);
            catalog.put(category.getName(), category);
            return category;
        });

        initializer.run();
        initializer.run();

        assertSame(existing, catalog.get("FAST_FOOD"));
        assertEquals(Map.of(
                "FAST_FOOD", "Existing fast food description",
                "MAIN_COURSE", "Main course dishes",
                "DRINKS", "Beverages",
                "DESSERTS", "Sweet dishes",
                "STARTERS", "Appetizers"
        ), catalog.values().stream().collect(Collectors.toMap(CategoryEntity::getName, CategoryEntity::getDescription)));
        verify(repository, times(4)).save(any(CategoryEntity.class));
    }
}
