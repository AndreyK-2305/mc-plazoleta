package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderItemResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderDetailResponseMapperTest {

    private final IOrderDetailResponseMapper mapper = Mappers.getMapper(IOrderDetailResponseMapper.class);

    @Test
    void shouldMapEveryFieldAndPaginationMetadata() {
        Instant createdAt = Instant.parse("2026-11-29T12:30:00.123456Z");
        Order order = Order.restore(15L, 22L, 33L, null, createdAt, OrderStatus.PENDING,
                List.of(new OrderItem(7L, 3), new OrderItem(9L, 1)));
        var expected = new OrderDetailResponseDto(15L, 22L, 33L, null, createdAt, OrderStatus.PENDING,
                List.of(new OrderItemResponseDto(7L, 3), new OrderItemResponseDto(9L, 1)));

        assertEquals(new PaginatedResponseDto<>(List.of(expected), 1, 3, 4, 2),
                mapper.toResponse(new PaginatedResult<>(List.of(order), 1, 3, 4, 2)));
    }

    @Test
    void shouldMapEmptyPagesKeepingTheirTotal() {
        assertEquals(new PaginatedResponseDto<>(List.of(), 5, 10, 2, 1),
                mapper.toResponse(new PaginatedResult<>(List.of(), 5, 10, 2, 1)));
    }
}
