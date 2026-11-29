package com.pragma.plazoleta.domain.model;

public enum OrderStatus {
    PENDING,
    IN_PREPARATION,
    CANCELLED,
    READY,
    DELIVERED;

    public boolean isActive() {
        return this == PENDING || this == IN_PREPARATION || this == READY;
    }
}
