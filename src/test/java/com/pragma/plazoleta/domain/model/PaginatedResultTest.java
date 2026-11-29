package com.pragma.plazoleta.domain.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PaginatedResultTest {

    @Test
    void shouldMakeADefensiveImmutableCopyOfContent() {
        var original = new ArrayList<>(List.of("first"));
        var result = new PaginatedResult<>(original, 0, 10, 1, 1);
        original.add("late addition");

        assertEquals(List.of("first"), result.content());
        assertThrows(UnsupportedOperationException.class, () -> result.content().clear());
    }
}
