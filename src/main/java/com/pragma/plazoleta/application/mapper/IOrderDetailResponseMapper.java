package com.pragma.plazoleta.application.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderItemResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.domain.model.Order;
import com.pragma.plazoleta.domain.model.OrderItem;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IOrderDetailResponseMapper {

    OrderDetailResponseDto toResponse(Order order);

    OrderItemResponseDto toResponse(OrderItem item);

    default PaginatedResponseDto<OrderDetailResponseDto> toResponse(PaginatedResult<Order> result) {
        var content = result.content().stream().map(this::toResponse).toList();
        return new PaginatedResponseDto<>(content, result.page(), result.size(), result.totalElements(), result.totalPages());
    }
}
