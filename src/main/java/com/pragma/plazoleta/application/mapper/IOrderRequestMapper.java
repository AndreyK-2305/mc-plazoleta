package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.request.OrderItemRequestDto;
import com.pragma.plazoleta.domain.model.OrderItem;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

import java.util.List;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IOrderRequestMapper {

    OrderItem toOrderItem(OrderItemRequestDto request);

    List<OrderItem> toOrderItems(List<OrderItemRequestDto> requests);
}
