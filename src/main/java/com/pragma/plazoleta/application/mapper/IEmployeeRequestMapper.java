package com.pragma.plazoleta.application.mapper;

import org.mapstruct.MappingConstants;
import com.pragma.plazoleta.application.dto.request.EmployeeRequestDto;
import com.pragma.plazoleta.domain.model.EmployeeRegistration;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = MappingConstants.ComponentModel.SPRING, unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IEmployeeRequestMapper {

    EmployeeRegistration toRegistration(EmployeeRequestDto request);
}
