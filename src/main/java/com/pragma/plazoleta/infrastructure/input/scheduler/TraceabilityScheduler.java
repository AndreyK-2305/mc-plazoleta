package com.pragma.plazoleta.infrastructure.input.scheduler;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.domain.usecase.TraceabilityPublicationUseCase;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

public class TraceabilityScheduler {

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceabilityScheduler.class);

    private final TraceabilityPublicationUseCase publication;

    public TraceabilityScheduler(TraceabilityPublicationUseCase publication) {
        this.publication = publication;
    }

    @Scheduled(fixedDelayString = InfrastructureProperties.TRACEABILITY_POLL_DELAY, scheduler = "traceabilityTaskScheduler")
    public void publishNext() {
        try {
            publication.publishNext();
        } catch (RuntimeException exception) {
            LOGGER.error("Traceability processing interrupted: {}", exception.getClass().getSimpleName());
        }
    }
}
