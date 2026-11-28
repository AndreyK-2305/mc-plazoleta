package com.pragma.plazoleta.infrastructure.out.jpa.adapter;

import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryJpaAdapterTest {

    @Mock
    private ICategoryRepository repository;

    @InjectMocks
    private CategoryJpaAdapter adapter;

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldDelegateCategoryExistenceCheck(boolean exists) {
        when(repository.existsById(42L)).thenReturn(exists);

        assertEquals(exists, adapter.existsById(42L));
        verify(repository).existsById(42L);
    }
}
