package com.pragma.plazoleta.application.mapper;

import com.pragma.plazoleta.application.dto.request.EmployeeRequestDto;
import com.pragma.plazoleta.domain.model.EmployeeRegistration;
import org.mapstruct.Mapper;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.ERROR)
public interface IEmployeeRequestMapper {

    EmployeeRegistration toRegistration(EmployeeRequestDto request);
}
