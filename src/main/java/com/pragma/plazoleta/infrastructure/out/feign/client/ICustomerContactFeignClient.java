package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.out.feign.dto.CustomerContactResponseDto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "customer-contact-service",
        url = "${services.users.url}"
)
public interface ICustomerContactFeignClient {

    @GetMapping("/internal/customers/{customerId}/contact")
    ResponseEntity<CustomerContactResponseDto> getCustomerContact(

            @PathVariable("customerId")
            Long customerId,

            @RequestHeader("X-Service-Token")
            String serviceToken
    );
}