package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.domain.spi.ITraceabilityPublicationPort;
import com.pragma.plazoleta.domain.spi.ITraceabilityServicePort;
import com.pragma.plazoleta.domain.spi.IUserEmailPort;
import com.pragma.plazoleta.domain.usecase.TraceabilityPublicationUseCase;
import com.pragma.plazoleta.infrastructure.input.scheduler.TraceabilityScheduler;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.TraceabilityOutboxAdapter;
import com.pragma.plazoleta.application.mapper.ITraceabilityResponseMapper;
import com.pragma.plazoleta.domain.api.IOrderTraceabilityServicePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.ITraceabilityQueryPort;
import com.pragma.plazoleta.domain.usecase.OrderTraceabilityUseCase;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.TraceabilityQueryClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.client.ITraceabilityFeignClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Clock;
import java.time.Duration;

@Configuration
public class TraceabilityConfiguration {

    @Bean
    public IOrderTraceabilityServicePort orderTraceabilityServicePort(
            IRestaurantPersistencePort restaurants, ITraceabilityQueryPort traceability) {
        return new OrderTraceabilityUseCase(restaurants, traceability);
    }

    @Bean
    public ITraceabilityQueryPort traceabilityQueryPort(ITraceabilityFeignClient client,
            ITraceabilityResponseMapper mapper, @Value(InfrastructureProperties.SERVICES_TRACEABILITY_INTERNAL_TOKEN_OPTIONAL) String token) {
        return new TraceabilityQueryClientAdapter(client, mapper, token);
    }

    @Bean
    public TraceabilityOutboxAdapter traceabilityOutbox(JdbcTemplate jdbc, Clock orderClock) {
        return new TraceabilityOutboxAdapter(jdbc, orderClock);
    }

    @Bean
    @ConditionalOnProperty(name = "orders.traceability.enabled", havingValue = "true")
    public TraceabilityScheduler traceabilityScheduler(
            ITraceabilityPublicationPort outbox, IUserEmailPort users, ITraceabilityServicePort traceability,
            @Value(InfrastructureProperties.ORDERS_TRACEABILITY_LEASE_MS) long leaseMs,
            @Value(InfrastructureProperties.ORDERS_TRACEABILITY_MAX_ATTEMPTS) int maxAttempts,
            @Value(InfrastructureProperties.SERVICES_USERS_USER_EMAIL_TOKEN) String usersToken,
            @Value(InfrastructureProperties.SERVICES_TRACEABILITY_INTERNAL_TOKEN) String traceabilityToken) {
        if (usersToken.isBlank() || traceabilityToken.isBlank()) {
            throw new IllegalStateException("Both internal credentials are required for traceability publication");
        }
        return new TraceabilityScheduler(new TraceabilityPublicationUseCase(
                outbox, users, traceability, Duration.ofMillis(leaseMs), maxAttempts));
    }

    @Bean(defaultCandidate = false)
    @ConditionalOnProperty(name = "orders.traceability.enabled", havingValue = "true")
    public ThreadPoolTaskScheduler traceabilityTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("order-traceability-");
        return scheduler;
    }
}
