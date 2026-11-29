package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.dto.request.DishStatusRequestDto;
import com.pragma.plazoleta.application.dto.request.DishUpdateRequestDto;
import com.pragma.plazoleta.application.handler.IDishHandler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.Map;

@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/dishes")
@RequiredArgsConstructor
@Tag(name = "Dishes", description = "Dish operations")
public class DishRestController {

    private final IDishHandler dishHandler;

    @Operation(
            summary = "Create a dish",
            description = "Create an active dish for an existing restaurant and category"
    )
    @ApiResponses({
            @ApiResponse(
                    responseCode = "201",
                    description = "Dish created",
                    content = @Content
            ),
            @ApiResponse(
                    responseCode = "400",
                    description = "Invalid request or dish price"
            ),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token"),
            @ApiResponse(responseCode = "403", description = "Restaurant owner role and ownership required"),
            @ApiResponse(
                    responseCode = "404",
                    description = "Restaurant or category not found"
            )
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> createDish(
            @Valid @RequestBody DishRequestDto dishRequestDto,
            @AuthenticationPrincipal Jwt jwt
    ) {
        Long ownerId = Long.valueOf(jwt.getSubject());

        dishHandler.createDish(dishRequestDto, ownerId);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .build();
    }

    @Operation(
            summary = "Update a dish",
            description = "Update the price, the description, or both. Omitted fields retain their values."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Dish updated", content = @Content),
            @ApiResponse(responseCode = "400", description = "Invalid update request"),
            @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token"),
            @ApiResponse(responseCode = "403", description = "Restaurant owner role and ownership required"),
            @ApiResponse(responseCode = "404", description = "Dish not found")
    })
    @PatchMapping(
            path = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    public ResponseEntity<Void> updateDish(
            @Parameter(description = "ID of the dish to update", example = "1") @PathVariable("id") Long id,
            @Valid @RequestBody DishUpdateRequestDto request,
            @AuthenticationPrincipal Jwt jwt
    ) {
        Long ownerId = Long.valueOf(jwt.getSubject());

        dishHandler.updateDish(id, request, ownerId);

        return ResponseEntity.noContent().build();
    }

    @PatchMapping(path = "/{id}/status", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Set a dish's active status",
            description = "An OWNER can enable or disable dishes in an owned restaurant. Repeating a state is safe. "
                    + "Only the active flag is changed. Use PATCH /dishes/{id} for price or description.",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(implementation = DishStatusRequestDto.class),
                    examples = {
                            @ExampleObject(name = "Disable", value = "{\"active\":false}"),
                            @ExampleObject(name = "Enable", value = "{\"active\":true}")
                    })),
            responses = {
                    @ApiResponse(responseCode = "204", description = "Status set or already set", content = @Content),
                    @ApiResponse(responseCode = "400", description = "Expected only a required JSON boolean active"),
                    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token"),
                    @ApiResponse(responseCode = "403", description = "Owner role and restaurant ownership required"),
                    @ApiResponse(responseCode = "404", description = "Dish not found")
            })
    public ResponseEntity<Void> updateDishStatus(
            @PathVariable("id") Long id,
            @Valid @RequestBody DishStatusRequestDto request,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt
    ) {
        dishHandler.updateDishStatus(id, request.getActive(), Long.valueOf(jwt.getSubject()));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableDishRequest() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid dish request body"));
    }
}
