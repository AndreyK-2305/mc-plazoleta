package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageRequestDto;
import com.pragma.plazoleta.infrastructure.out.feign.dto.OrderReadyMessageResponseDto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "messaging-service",
        url = InfrastructureProperties.MESSAGING_URL
)
public interface IMessagingFeignClient {

    @PostMapping(
            value = "/internal/messages/order-ready",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    ResponseEntity<OrderReadyMessageResponseDto> sendOrderReady(

            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER)
            String serviceToken,

            @RequestBody
            OrderReadyMessageRequestDto request
    );
}