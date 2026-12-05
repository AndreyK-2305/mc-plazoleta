package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.infrastructure.out.feign.dto.CustomerContactResponseDto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "customer-contact-service",
        url = InfrastructureProperties.USERS_URL
)
public interface ICustomerContactFeignClient {

    @GetMapping("/internal/customers/{customerId}/contact")
    ResponseEntity<CustomerContactResponseDto> getCustomerContact(

            @PathVariable("customerId")
            Long customerId,

            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER)
            String serviceToken
    );
}