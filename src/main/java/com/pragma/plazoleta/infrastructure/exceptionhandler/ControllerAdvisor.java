package com.pragma.plazoleta.infrastructure.exceptionhandler;

import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.domain.exception.*;
import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import com.pragma.plazoleta.infrastructure.exception.UserServiceUnavailableException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;

import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class ControllerAdvisor {

    @ExceptionHandler({InvalidRestaurantNameException.class, InvalidOwnerRoleException.class})
    public ResponseEntity<Map<String, String>> handleInvalidRestaurant(DomainException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(InvalidTraceabilityQueryException.class)
    public ResponseEntity<Map<String, String>> handleInvalidTraceabilityQuery(InvalidTraceabilityQueryException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(TraceabilityIntegrationException.class)
    public ResponseEntity<Map<String, String>> handleTraceabilityIntegration(TraceabilityIntegrationException exception) {
        if (exception.isRetryable()) {
            return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "Traceability service is unavailable");
        }
        return errorResponse(HttpStatus.BAD_GATEWAY, "Invalid response from traceability service");
    }

    @ExceptionHandler(InvalidPaginationException.class)
    public ResponseEntity<Map<String, String>> handleInvalidPagination(InvalidPaginationException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(OwnerNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleMissingOwner(OwnerNotFoundException exception) {
        return errorResponse(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(RestaurantAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleDuplicateNit(RestaurantAlreadyExistsException exception) {
        return errorResponse(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(UserServiceResponseException.class)
    public ResponseEntity<Map<String, String>> handleInvalidUsersResponse() {
        return errorResponse(HttpStatus.BAD_GATEWAY, "Invalid response from users service");
    }

    @ExceptionHandler(UserServiceUnavailableException.class)
    public ResponseEntity<Map<String, String>> handleUsersUnavailable() {
        return errorResponse(HttpStatus.SERVICE_UNAVAILABLE, "Users service is unavailable");
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationException(
            MethodArgumentNotValidException exception) {
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.putIfAbsent(error.getField(), error.getDefaultMessage()));

        return ResponseEntity.badRequest().body(Map.of(
                HttpConstants.MESSAGE_KEY, "Request validation failed",
                "errors", errors));
    }

    private ResponseEntity<Map<String, String>> errorResponse(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of(HttpConstants.MESSAGE_KEY, message));
    }

    @ExceptionHandler(InvalidDishPriceException.class)
    public ResponseEntity<Map<String, String>> handleInvalidDishPrice(
            InvalidDishPriceException exception
    ) {
        return errorResponse(
                HttpStatus.BAD_REQUEST,
                exception.getMessage()
        );
    }

    @ExceptionHandler({
            RestaurantNotFoundException.class,
            CategoryNotFoundException.class
    })
    public ResponseEntity<Map<String, String>> handleMissingDishReference(
            DomainException exception
    ) {
        return errorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage()
        );
    }

    @ExceptionHandler(RestaurantOwnershipException.class)
    public ResponseEntity<Map<String, String>> handleRestaurantOwnership(RestaurantOwnershipException exception) {
        return errorResponse(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    @ExceptionHandler(InvalidEmployeeRequestException.class)
    public ResponseEntity<Map<String, String>> handleInvalidEmployee(InvalidEmployeeRequestException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler({EmployeeAssociationConflictException.class, EmployeeProvisioningConflictException.class})
    public ResponseEntity<Map<String, String>> handleEmployeeConflict(DomainException exception) {
        return errorResponse(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(DishNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleDishNotFound(DishNotFoundException exception) {
        return errorResponse(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler(InvalidDishUpdateException.class)
    public ResponseEntity<Map<String, String>> handleInvalidDishUpdate(InvalidDishUpdateException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler({InvalidOrderException.class, DishRestaurantMismatchException.class, InvalidOrderListingException.class})
    public ResponseEntity<Map<String, String>> handleInvalidOrder(DomainException exception) {
        return errorResponse(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler({ActiveOrderAlreadyExistsException.class, InactiveDishException.class})
    public ResponseEntity<Map<String, String>> handleOrderConflict(DomainException exception) {
        return errorResponse(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(EmployeeRestaurantNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleMissingEmployeeRestaurant(EmployeeRestaurantNotFoundException exception) {
        return errorResponse(HttpStatus.FORBIDDEN, exception.getMessage());
    }

    @ExceptionHandler(OrderNotFoundException.class)
    public ResponseEntity<Map<String, String>> handleOrderNotFound(
            OrderNotFoundException exception
    ) {
        return errorResponse(
                HttpStatus.NOT_FOUND,
                exception.getMessage()
        );
    }

    @ExceptionHandler(InvalidOrderStateException.class)
    public ResponseEntity<Map<String, String>> handleInvalidOrderState(
            InvalidOrderStateException exception
    ) {
        return errorResponse(
                HttpStatus.CONFLICT,
                exception.getMessage()
        );
    }

    @ExceptionHandler(OrderEmployeeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleOrderEmployeeMismatch(
            OrderEmployeeMismatchException exception
    ) {

        return errorResponse(
                HttpStatus.FORBIDDEN,
                exception.getMessage()
        );
    }
}
