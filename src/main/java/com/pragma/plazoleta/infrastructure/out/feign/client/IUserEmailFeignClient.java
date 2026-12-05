package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserEmailResponseDto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "user-email-service",
        url = InfrastructureProperties.USERS_URL
)
public interface IUserEmailFeignClient {

    @GetMapping("/internal/customers/{customerId}/email")
    ResponseEntity<UserEmailResponseDto> getCustomerEmail(

            @PathVariable("customerId")
            Long customerId,

            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER)
            String serviceToken
    );

    @GetMapping("/internal/employees/{employeeId}/email")
    ResponseEntity<UserEmailResponseDto> getEmployeeEmail(

            @PathVariable("employeeId")
            Long employeeId,

            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER)
            String serviceToken
    );
}