package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.request.OrderItemRequestDto;
import com.pragma.plazoleta.domain.model.OrderItem;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OrderRequestMapperTest {

    private final IOrderRequestMapper mapper = Mappers.getMapper(IOrderRequestMapper.class);

    @Test
    void shouldMapOneItemWithoutChangingItsValues() {
        assertEquals(new OrderItem(Long.MAX_VALUE, Integer.MAX_VALUE),
                mapper.toOrderItem(new OrderItemRequestDto(Long.MAX_VALUE, Integer.MAX_VALUE)));
    }

    @Test
    void shouldMapAllItemsInRequestOrder() {
        var requests = List.of(new OrderItemRequestDto(8L, 1), new OrderItemRequestDto(5L, 2));

        assertEquals(List.of(new OrderItem(8L, 1), new OrderItem(5L, 2)), mapper.toOrderItems(requests));
    }
}
