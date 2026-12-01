package com.pragma.plazoleta.domain.spi;

import com.pragma.plazoleta.domain.model.TraceabilityEvent;

public interface ITraceabilityOutboxPort {

    void append(TraceabilityEvent transition);
}
