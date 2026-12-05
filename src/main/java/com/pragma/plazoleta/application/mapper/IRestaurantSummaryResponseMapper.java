package com.pragma.plazoleta.application.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantSummaryResponseDto;
import com.pragma.plazoleta.domain.model.PaginatedResult;
import com.pragma.plazoleta.domain.model.RestaurantSummary;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IRestaurantSummaryResponseMapper {

    RestaurantSummaryResponseDto toResponse(RestaurantSummary summary);

    default PaginatedResponseDto<RestaurantSummaryResponseDto> toResponse(PaginatedResult<RestaurantSummary> result) {
        var content = result.content().stream().map(this::toResponse).toList();
        return new PaginatedResponseDto<>(
                content, result.page(), result.size(), result.totalElements(), result.totalPages());
    }
}
