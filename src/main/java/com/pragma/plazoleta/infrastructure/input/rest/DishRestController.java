package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.request.DishRequestDto;
import com.pragma.plazoleta.application.handler.IDishHandler;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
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

import java.util.Map;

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
            @ApiResponse(
                    responseCode = "404",
                    description = "Restaurant or category not found"
            )
    })
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> createDish(
            @Valid @RequestBody DishRequestDto dishRequestDto
    ) {
        dishHandler.createDish(dishRequestDto);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .build();
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableDishRequest() {
        return ResponseEntity.badRequest().body(Map.of("message", "Invalid dish request body"));
    }
}
