package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.handler.IOrderHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequiredArgsConstructor
@Tag(name = "Orders", description = "Order operations")
@SecurityRequirement(name = "bearerAuth")
public class OrderRestController {

    private final IOrderHandler handler;

    @PostMapping(path = "/orders", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Create an order",
            description = "Requires CUSTOMER. Include distinct active dishes from one restaurant and positive integer "
                    + "quantities. The order starts in PENDING. One active order per customer is allowed across all "
                    + "restaurants. The active states are PENDING, IN_PREPARATION, and READY.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = OrderRequestDto.class),
                    examples = @ExampleObject(value = """
                            {
                              "restaurantId": 1,
                              "items": [{"dishId": 5, "quantity": 2}, {"dishId": 8, "quantity": 1}]
                            }
                            """))))
    @ApiResponse(responseCode = "201", description = "Order committed", content = @Content(
            mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = OrderResponseDto.class),
            examples = @ExampleObject(value = "{\"orderId\": 1}")))
    @ApiResponse(responseCode = "400", description = "Invalid request, repeated dishes, or dishes from another restaurant")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Customer role required")
    @ApiResponse(responseCode = "404", description = "Restaurant or dish not found")
    @ApiResponse(responseCode = "409", description = "Customer already has an active order or a dish is inactive")
    public ResponseEntity<OrderResponseDto> createOrder(
            @Valid @RequestBody OrderRequestDto request,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt
    ) {
        Long customerId = Long.valueOf(jwt.getSubject());
        OrderResponseDto response = handler.createOrder(request, customerId);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableOrderRequest() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid order request body"));
    }
}
