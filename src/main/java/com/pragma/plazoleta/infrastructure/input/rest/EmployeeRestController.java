package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.application.dto.request.EmployeeRequestDto;
import com.pragma.plazoleta.application.dto.response.EmployeeResponseDto;
import com.pragma.plazoleta.application.handler.impl.EmployeeHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
public class EmployeeRestController {

    private final EmployeeHandler employeeHandler;

    @PostMapping(path = "/restaurants/{restaurantId}/employees", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Provision an employee for an owned restaurant",
            description = "Reuse the same idempotency key and employee data to resume an interrupted operation.",
            responses = {
                    @ApiResponse(responseCode = "201", description = "Employee active and associated, including retries"),
                    @ApiResponse(responseCode = "400", description = "Invalid request or EMPLOYEE role ID"),
                    @ApiResponse(responseCode = "401", description = "Missing or invalid bearer token"),
                    @ApiResponse(responseCode = "403", description = "OWNER role and restaurant ownership required"),
                    @ApiResponse(responseCode = "404", description = "Restaurant not found"),
                    @ApiResponse(responseCode = "409", description = "Email, idempotency or association conflict"),
                    @ApiResponse(responseCode = "502", description = "Unexpected response from users service"),
                    @ApiResponse(responseCode = "503", description = "Users service unavailable")
            })
    public ResponseEntity<EmployeeResponseDto> provision(
            @PathVariable("restaurantId") @Positive long restaurantId,
            @Parameter(schema = @Schema(type = "string", format = "uuid"))
            @RequestHeader(HttpConstants.IDEMPOTENCY_KEY_HEADER) @Pattern(regexp = HttpConstants.UUID_PATTERN) String operationId,
            @Valid @RequestBody EmployeeRequestDto request,
            @Parameter(hidden = true) @AuthenticationPrincipal Jwt jwt
    ) {
        EmployeeResponseDto response = employeeHandler.provision(
                restaurantId, Long.parseLong(jwt.getSubject()), UUID.fromString(operationId), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableEmployeeRequest() {
        return ResponseEntity.badRequest().body(Map.of(HttpConstants.MESSAGE_KEY, "Invalid employee request body"));
    }
}
