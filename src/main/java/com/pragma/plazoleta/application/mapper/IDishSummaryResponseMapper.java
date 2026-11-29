package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.response.DishSummaryResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.domain.model.DishSummary;
import com.pragma.plazoleta.domain.model.PaginatedResult;

import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(
        componentModel = "spring",
        unmappedTargetPolicy = ReportingPolicy.ERROR
)
public interface IDishSummaryResponseMapper {

    DishSummaryResponseDto toResponse(DishSummary summary);

    default PaginatedResponseDto<DishSummaryResponseDto> toResponse(
            PaginatedResult<DishSummary> result
    ) {
        var content = result.content()
                .stream()
                .map(this::toResponse)
                .toList();

        return new PaginatedResponseDto<>(
                content,
                result.page(),
                result.size(),
                result.totalElements(),
                result.totalPages()
        );
    }
}