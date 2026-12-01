package com.pragma.plazoleta.infrastructure.out.feign.adapter;

import com.pragma.plazoleta.application.dto.response.OrderTraceabilityResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto;
import com.pragma.plazoleta.application.dto.response.RestaurantEfficiencyResponseDto.Transition;
import com.pragma.plazoleta.application.mapper.ITraceabilityResponseMapper;
import com.pragma.plazoleta.domain.exception.OrderNotFoundException;
import com.pragma.plazoleta.domain.exception.TraceabilityIntegrationException;
import com.pragma.plazoleta.domain.model.OrderStatus;
import com.pragma.plazoleta.domain.model.OrderTraceability;
import com.pragma.plazoleta.domain.model.RestaurantEfficiency;
import com.pragma.plazoleta.domain.spi.ITraceabilityQueryPort;
import com.pragma.plazoleta.infrastructure.out.feign.client.ITraceabilityFeignClient;
import feign.FeignException;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.function.Supplier;

@RequiredArgsConstructor
public class TraceabilityQueryClientAdapter implements ITraceabilityQueryPort {
    private final ITraceabilityFeignClient client;
    private final ITraceabilityResponseMapper mapper;
    private final String serviceToken;

    @Override
    public RestaurantEfficiency getEfficiency(long restaurantId) {
        RestaurantEfficiencyResponseDto body = read(() -> client.getEfficiency(serviceToken, restaurantId), false);
        if (body.restaurantId() == null || body.restaurantId() != restaurantId
                || body.totalDeliveredOrders() == null || body.orders() == null || body.employees() == null
                || !validAverage(body.averageOrderDurationSeconds())
                || body.orders().stream().anyMatch(order -> order == null || !positive(order.orderId())
                        || !validHistory(order.status(), order.transitions())
                        || !validDuration(order.totalDurationSeconds())
                        || !validDuration(order.preparationDurationSeconds()))
                || body.employees().stream().anyMatch(employee -> employee == null || !positive(employee.employeeId())
                        || !positive(employee.deliveredOrders()) || !validAverage(employee.averageOrderDurationSeconds())
                        || !validAverage(employee.averagePreparationDurationSeconds()))
                || body.totalDeliveredOrders() != body.orders().stream()
                        .filter(order -> order.status() == OrderStatus.DELIVERED).count()) {
            throw invalidResponse();
        }
        return mapper.toDomain(body);
    }

    @Override
    public OrderTraceability getOrderTraceability(long orderId, long customerId) {
        OrderTraceabilityResponseDto body = read(() -> client.getOrderTraceability(serviceToken, orderId, customerId),
                true);
        if (body.orderId() == null || body.orderId() != orderId || !validHistory(body.status(), body.transitions())) {
            throw invalidResponse();
        }
        return mapper.toDomain(body);
    }

    private <T> T read(Supplier<ResponseEntity<T>> request, boolean orderLookup) {
        if (serviceToken.isBlank()) {
            throw new TraceabilityIntegrationException("Traceability credential is not configured", true);
        }
        try {
            ResponseEntity<T> response = request.get();
            if (response == null || response.getStatusCode() != HttpStatus.OK || response.getBody() == null) {
                throw invalidResponse();
            }
            return response.getBody();
        } catch (FeignException exception) {
            if (orderLookup && exception.status() == HttpStatus.NOT_FOUND.value()) {
                throw new OrderNotFoundException();
            }
            throw TraceabilityFeignErrors.translate("Traceability service", exception);
        }
    }

    private static boolean validHistory(OrderStatus status, List<Transition> transitions) {
        return status != null && transitions != null && !transitions.isEmpty()
                && transitions.stream().allMatch(event -> event != null && event.occurredAt() != null
                        && event.newStatus() != null)
                && transitions.getLast().newStatus() == status;
    }

    private static boolean positive(Long value) {
        return value != null && value > 0;
    }

    private static boolean validDuration(Long value) {
        return value == null || value >= 0;
    }

    private static boolean validAverage(Double value) {
        return value == null || (Double.isFinite(value) && value >= 0);
    }

    private static TraceabilityIntegrationException invalidResponse() {
        return new TraceabilityIntegrationException("Unexpected traceability response", false);
    }
}
