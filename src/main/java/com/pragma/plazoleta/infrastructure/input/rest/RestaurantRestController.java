package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.application.dto.request.RestaurantRequestDto;
import com.pragma.plazoleta.application.dto.response.PaginatedResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantSummaryResponseDto;
import com.pragma.plazoleta.application.dto.response.DishSummaryResponseDto;
import com.pragma.plazoleta.application.handler.IDishHandler;
import com.pragma.plazoleta.application.handler.IRestaurantHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;

@SecurityRequirement(name = "bearerAuth")
@RestController
@RequestMapping("/restaurants")
@RequiredArgsConstructor
@Tag(name = "Restaurants", description = "Restaurant operations")
public class RestaurantRestController {

    private final IRestaurantHandler restaurantHandler;
    private final IDishHandler dishHandler;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "List restaurants for customers",
            description = "Returns a zero-based page ordered by name and ID ascending. Empty pages return 200.")
    @ApiResponse(responseCode = "200", description = "Restaurant page", useReturnTypeSchema = true,
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    examples = @ExampleObject(value = """
                                    {
                                      "content":[{"id":1,"name":"Arepas del Valle","logoUrl":"https://example.com/arepas.png"}],
                                      "page":0,"size":10,"totalElements":1,"totalPages":1
                                    }
                                    """)))
    @ApiResponse(responseCode = "400", description = "Invalid page or size")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Customer role required")
    public PaginatedResponseDto<RestaurantSummaryResponseDto> listRestaurants(
            @Parameter(description = "Zero-based page number", schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Restaurants per page", schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "10"))
            @RequestParam(name = "size", defaultValue = "10") int size
    ) {
        return restaurantHandler.listRestaurants(page, size);
    }

    @Operation(summary = "Create a restaurant", description = "Create a restaurant for a user with the OWNER role.")
    @ApiResponse(responseCode = "201", description = "Restaurant created", content = @Content)
    @ApiResponse(responseCode = "400", description = "Invalid request, restaurant name, or owner role")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Administrator role required")
    @ApiResponse(responseCode = "404", description = "Restaurant owner not found")
    @ApiResponse(responseCode = "409", description = "A restaurant with this NIT already exists")
    @ApiResponse(responseCode = "502", description = "Invalid response from users service")
    @ApiResponse(responseCode = "503", description = "Users service is unavailable")
    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> createRestaurant(@Valid @RequestBody RestaurantRequestDto restaurantRequestDto) {
        restaurantHandler.createRestaurant(restaurantRequestDto);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping("/{restaurantId}/dishes")
    @Operation(summary = "List a restaurant's dishes for customers",
            description = "Requires CUSTOMER. Lists active dishes ordered by ID ascending. "
                    + "An optional category filters the results and totals. Empty pages return 200.")
    @ApiResponse(responseCode = "200", description = "Page of active dishes", useReturnTypeSchema = true,
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                    schema = @Schema(ref = "#/components/schemas/PaginatedResponseDtoDishSummaryResponseDto"),
                    examples = @ExampleObject(value = """
                            {
                              "content": [
                                {
                                  "id": 7,
                                  "name": "Hamburger",
                                  "price": 15000,
                                  "description": "Classic hamburger",
                                  "imageUrl": "https://example.com/hamburger.png",
                                  "categoryId": 2
                                }
                              ],
                              "page": 0,
                              "size": 10,
                              "totalElements": 1,
                              "totalPages": 1
                            }
                            """)))
    @ApiResponse(responseCode = "400", description = "Invalid pagination or non-numeric parameter")
    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token")
    @ApiResponse(responseCode = "403", description = "Customer role required")
    @ApiResponse(responseCode = "404", description = "Restaurant or category not found")
    public ResponseEntity<PaginatedResponseDto<DishSummaryResponseDto>> listDishes(
            @Parameter(description = "ID of an existing restaurant", example = "1",
                    schema = @Schema(type = "integer", format = "int64"))
            @PathVariable("restaurantId") Long restaurantId,
            @Parameter(description = "ID of an existing category. Omit to include all categories.", example = "2",
                    schema = @Schema(type = "integer", format = "int64"))
            @RequestParam(name = "categoryId", required = false) Long categoryId,
            @Parameter(description = "Zero-based page number", schema = @Schema(type = "integer", format = "int32",
                    minimum = "0", maximum = "2147483647", defaultValue = "0"))
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Dishes per page", schema = @Schema(type = "integer", format = "int32",
                    minimum = "1", maximum = "100", defaultValue = "10"))
            @RequestParam(name = "size", defaultValue = "10") int size
    ) {
        return ResponseEntity.ok(
                dishHandler.listDishes(
                        restaurantId,
                        categoryId,
                        page,
                        size
                )
        );
    }
}
