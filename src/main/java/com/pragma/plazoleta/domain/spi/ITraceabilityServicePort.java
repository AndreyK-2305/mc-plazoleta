package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.TraceabilityEvent;

public interface ITraceabilityServicePort {

    void publishEvent(TraceabilityEvent event);
}