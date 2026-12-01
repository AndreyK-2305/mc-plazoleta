package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.response.OrderTraceabilityResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto;
import com.pragma.plazoleta.application.handler.impl.OrderTraceabilityHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class OrderTraceabilityRestController {
    private final OrderTraceabilityHandler handler;

    @GetMapping("/restaurants/{restaurantId}/orders/efficiency")
    @Operation(summary = "Get order efficiency and timelines for a restaurant owned by the caller",
            description = "OWNER only. Durations use event timestamps and are returned in seconds.")
    @ApiResponse(responseCode = "200", description = "Restaurant efficiency", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid restaurant ID")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Incorrect role or restaurant ownership")
    @ApiResponse(responseCode = "404", description = "Restaurant not found")
    @ApiResponse(responseCode = "502", description = "Invalid traceability response")
    @ApiResponse(responseCode = "503", description = "Traceability unavailable")
    public RestaurantEfficiencyResponseDto getEfficiency(@PathVariable("restaurantId") long restaurantId,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return handler.getEfficiency(restaurantId, Long.parseLong(jwt.getSubject()));
    }

    @GetMapping("/orders/{orderId}/traceability")
    @Operation(summary = "Get the transition timeline of the customer's own order", description = "CUSTOMER only.")
    @ApiResponse(responseCode = "200", description = "Order timeline", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "400", description = "Invalid order ID")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Incorrect role")
    @ApiResponse(responseCode = "404", description = "History missing or belongs to another customer")
    @ApiResponse(responseCode = "502", description = "Invalid traceability response")
    @ApiResponse(responseCode = "503", description = "Traceability unavailable")
    public OrderTraceabilityResponseDto getOrderTraceability(@PathVariable("orderId") long orderId,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt) {
        return handler.getOrderTraceability(orderId, Long.parseLong(jwt.getSubject()));
    }
}
