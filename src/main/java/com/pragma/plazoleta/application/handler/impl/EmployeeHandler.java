package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.dto.request.EmployeeRequestDto;
import com.pragma.plazoleta.application.dto.response.EmployeeResponseDto;
import com.pragma.plazoleta.application.mapper.IEmployeeRequestMapper;
import com.pragma.plazoleta.domain.api.IEmployeeServicePort;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EmployeeHandler {

    private final IEmployeeServicePort servicePort;
    private final IEmployeeRequestMapper mapper;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public EmployeeResponseDto provision(long restaurantId, long ownerId, UUID operationId, EmployeeRequestDto request) {
        return new EmployeeResponseDto(
                servicePort.provisionEmployee(restaurantId, ownerId, operationId, mapper.toRegistration(request)));
    }
}
