package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.application.dto.request.OrderRequestDto;
import com.pragma.plazoleta.application.dto.response.OrderDetailResponseDto;
import com.pragma.plazoleta.application.dto.response.OrderResponseDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.handler.IOrderHandler;
import com.pragma.plazoleta.application.dto.request.DeliverOrderRequestDto;
import com.pragma.plazoleta.domain.model.DeliveryResult;
import com.pragma.plazoleta.domain.exception.InvalidOrderListingException;
import com.pragma.plazoleta.domain.model.OrderStatus;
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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;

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

    @GetMapping(path = "/orders", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List orders for an employee's restaurant",
            description = "Requires EMPLOYEE. The restaurant is determined from the authenticated employee's association. "
                    + "Orders are filtered by status and sorted by creation time and ID ascending.")
    @ApiResponse(responseCode = "200", description = "Order page, including empty pages", useReturnTypeSchema = true,
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, examples = @ExampleObject(value = """
                    {
                      "content": [{
                        "id": 12, "customerId": 61, "restaurantId": 4, "employeeId": null,
                        "createdAt": "2026-11-29T12:30:00.123456Z", "status": "PENDING",
                        "items": [{"dishId": 5, "quantity": 2}, {"dishId": 8, "quantity": 1}]
                      }],
                      "page": 0, "size": 10, "totalElements": 1, "totalPages": 1
                    }
                    """)))
    @ApiResponse(responseCode = "400", description = "Missing or invalid status, or invalid pagination")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "EMPLOYEE role and a restaurant association are required")
    public PaginatedResponseDto<OrderDetailResponseDto> listOrders(
            @Parameter(description = "Exact order status", schema = @Schema(implementation = OrderStatus.class))
            @RequestParam(name = "status") String status,
            @Parameter(description = "Zero-based page number", schema = @Schema(type = "integer", format = "int32",
                    minimum = "0", maximum = "2147483647", defaultValue = "0"))
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Orders per page", schema = @Schema(type = "integer", format = "int32",
                    minimum = "1", maximum = "100", defaultValue = "10"))
            @RequestParam(name = "size", defaultValue = "10") int size,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt
    ) {
        OrderStatus orderStatus;
        try {
            orderStatus = OrderStatus.valueOf(status);
        } catch (IllegalArgumentException exception) {
            throw new InvalidOrderListingException("Invalid order status");
        }
        return handler.listOrders(Long.valueOf(jwt.getSubject()), orderStatus, page, size);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableOrderRequest() {
        return ResponseEntity.badRequest().body(Map.of(HttpConstants.MESSAGE_KEY, "Invalid order request body"));
    }
    @PatchMapping("/orders/{orderId}/assign")
    @Operation(
            summary = "Assign an order to the authenticated employee",
            description = """
                Requires EMPLOYEE. The order must belong to the
                employee's restaurant, be in PENDING status,
                and have no assigned employee.

                The operation assigns the authenticated employee
                and changes the order status to IN_PREPARATION.
                """
    )
    @ApiResponse(
            responseCode = "204",
            description = "Order assigned successfully"
    )
    @ApiResponse(
            responseCode = "400",
            description = "Invalid order ID"
    )
    @ApiResponse(
            responseCode = "401",
            description = "Missing or invalid bearer token"
    )
    @ApiResponse(
            responseCode = "403",
            description = "Employee role and restaurant association required"
    )
    @ApiResponse(
            responseCode = "404",
            description = "Order not found in the employee's restaurant"
    )
    @ApiResponse(
            responseCode = "409",
            description = "Order is not pending or already assigned"
    )
    public ResponseEntity<Void> assignOrder(
            @Parameter(
                    description = "Order ID",
                    schema = @Schema(
                            type = "integer",
                            format = "int64",
                            minimum = "1"
                    )
            )
            @PathVariable("orderId") Long orderId,

            @Parameter(hidden = true)
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long employeeId = Long.valueOf(jwt.getSubject());

        handler.assignOrder(orderId, employeeId);

        return ResponseEntity.noContent().build();
    }
    @PatchMapping("/orders/{orderId}/ready")
    @Operation(
            summary = "Mark an order as ready",
            description = """
                Requires EMPLOYEE. The order must belong to the
                employee's restaurant, be assigned to the
                authenticated employee and be IN_PREPARATION.

                The operation changes the order status to READY,
                generates a security PIN and registers a pending
                SMS notification.

                Notification processing is asynchronous.
                A successful response does not guarantee
                that the SMS has been delivered.
                """
    )
    @ApiResponse(
            responseCode = "204",
            description = "Order marked as ready and notification registered",
            content = @Content
    )
    @ApiResponse(
            responseCode = "400",
            description = "Invalid order ID"
    )
    @ApiResponse(
            responseCode = "401",
            description = "Missing or invalid bearer token"
    )
    @ApiResponse(
            responseCode = "403",
            description = """
                Employee role, restaurant association
                and order assignment are required
                """
    )
    @ApiResponse(
            responseCode = "404",
            description = "Order not found in the employee's restaurant"
    )
    @ApiResponse(
            responseCode = "409",
            description = "Order is not in preparation"
    )
    public ResponseEntity<Void> markOrderAsReady(

            @Parameter(
                    description = "Order ID",
                    schema = @Schema(
                            type = "integer",
                            format = "int64",
                            minimum = "1"
                    )
            )
            @PathVariable("orderId") Long orderId,

            @Parameter(hidden = true)
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long employeeId = Long.valueOf(jwt.getSubject());

        handler.markOrderAsReady(orderId, employeeId);

        return ResponseEntity.noContent().build();
    }

    @PatchMapping(
            path = "/orders/{orderId}/deliver",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    @Operation(
            summary = "Deliver an order",
            description = """
                Requires EMPLOYEE. The order must belong to the
                employee's restaurant, be assigned to the
                authenticated employee and be READY.

                A valid security PIN is required to deliver
                the order.

                Five failed attempts trigger a temporary
                five-minute lock.
                """
    )
    @ApiResponse(
            responseCode = "204",
            description = "Order delivered successfully",
            content = @Content
    )
    @ApiResponse(
            responseCode = "400",
            description = "Invalid request or incorrect delivery PIN"
    )
    @ApiResponse(
            responseCode = "401",
            description = "Missing or invalid bearer token"
    )
    @ApiResponse(
            responseCode = "403",
            description = "Employee role and order assignment required"
    )
    @ApiResponse(
            responseCode = "404",
            description = "Order not found in the employee's restaurant"
    )
    @ApiResponse(
            responseCode = "409",
            description = "Order is not ready for delivery"
    )
    @ApiResponse(
            responseCode = "429",
            description = "Too many failed delivery PIN attempts"
    )
    public ResponseEntity<Map<String, String>> deliverOrder(

            @PathVariable("orderId") Long orderId,

            @Valid @RequestBody DeliverOrderRequestDto request,

            @Parameter(hidden = true)
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long employeeId = Long.valueOf(jwt.getSubject());

        DeliveryResult result = handler.deliverOrder(
                orderId,
                employeeId,
                request
        );

        return switch (result) {

            case DELIVERED ->
                    ResponseEntity.noContent().build();

            case INVALID_PIN ->
                    ResponseEntity.badRequest().body(
                            Map.of(HttpConstants.MESSAGE_KEY, "Invalid delivery PIN")
                    );

            case TOO_MANY_ATTEMPTS ->
                    ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                            .body(Map.of(
                                    HttpConstants.MESSAGE_KEY,
                                    "Too many delivery PIN attempts"
                            ));
        };
    }

    @PatchMapping("/orders/{orderId}/cancel")
    @Operation(
            summary = "Cancel an order",
            description = """
                Requires CUSTOMER. Only the customer who
                created the order can cancel it.

                Only orders in PENDING status can be cancelled.

                Successful cancellation changes the order
                status to CANCELLED and allows the customer
                to create a new order.
                """
    )
    @ApiResponse(
            responseCode = "204",
            description = "Order cancelled successfully",
            content = @Content
    )
    @ApiResponse(
            responseCode = "400",
            description = "Invalid order ID"
    )
    @ApiResponse(
            responseCode = "401",
            description = "Missing or invalid bearer token"
    )
    @ApiResponse(
            responseCode = "403",
            description = "Customer role required"
    )
    @ApiResponse(
            responseCode = "404",
            description = "Order not found for the authenticated customer"
    )
    @ApiResponse(
            responseCode = "409",
            description = "Order is no longer pending"
    )
    public ResponseEntity<Void> cancelOrder(

            @Parameter(
                    description = "Order ID",
                    schema = @Schema(
                            type = "integer",
                            format = "int64",
                            minimum = "1"
                    )
            )
            @PathVariable("orderId") Long orderId,

            @Parameter(hidden = true)
            @AuthenticationPrincipal Jwt jwt
    ) {

        Long customerId = Long.valueOf(jwt.getSubject());

        handler.cancelOrder(orderId, customerId);

        return ResponseEntity.noContent().build();
    }
}
