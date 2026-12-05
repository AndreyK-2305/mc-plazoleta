package com.pragma.plazoleta.application.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.application.dto.response.OrderTraceabilityResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto;
import com.pragma.plazoleta.domain.model.OrderTraceability;
import com.pragma.plazoleta.domain.model.RestaurantEfficiency;
import org.mapstruct.Mapper;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING)
public interface ITraceabilityResponseMapper {
    RestaurantEfficiencyResponseDto toResponse(RestaurantEfficiency efficiency);

    RestaurantEfficiency toDomain(RestaurantEfficiencyResponseDto response);

    OrderTraceabilityResponseDto toResponse(OrderTraceability traceability);

    OrderTraceability toDomain(OrderTraceabilityResponseDto response);
}
