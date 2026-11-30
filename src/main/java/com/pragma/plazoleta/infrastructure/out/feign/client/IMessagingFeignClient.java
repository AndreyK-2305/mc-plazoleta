package com.pragma.plazoleta.infrastructure.out.feign.client;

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
        url = "${services.messaging.url}"
)
public interface IMessagingFeignClient {

    @PostMapping(
            value = "/internal/messages/order-ready",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    ResponseEntity<OrderReadyMessageResponseDto> sendOrderReady(

            @RequestHeader("X-Service-Token")
            String serviceToken,

            @RequestBody
            OrderReadyMessageRequestDto request
    );
}