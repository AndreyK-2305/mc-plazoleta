package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.infrastructure.out.feign.dto.TraceabilityEventRequestDto;

import org.springframework.cloud.openfeign.FeignClient;
import com.pragma.plazoleta.application.dto.response.OrderTraceabilityResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "traceability-service",
        url = InfrastructureProperties.TRACEABILITY_URL
)
public interface ITraceabilityFeignClient {

    @GetMapping("/internal/traceability/restaurants/{restaurantId}/efficiency")
    ResponseEntity<RestaurantEfficiencyResponseDto> getEfficiency(
            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER) String token, @PathVariable("restaurantId") long restaurantId);

    @GetMapping("/internal/traceability/orders/{orderId}")
    ResponseEntity<OrderTraceabilityResponseDto> getOrderTraceability(
            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER) String token, @PathVariable("orderId") long orderId,
            @RequestParam("customerId") long customerId);

    @PostMapping(
            path = "/internal/traceability/events",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    ResponseEntity<Void> publishEvent(

            @RequestHeader(HttpConstants.SERVICE_TOKEN_HEADER)
            String serviceToken,

            @RequestBody
            TraceabilityEventRequestDto request
    );
}