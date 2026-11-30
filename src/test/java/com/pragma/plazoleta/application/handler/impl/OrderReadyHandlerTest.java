package com.pragma.plazoleta.application.handler.impl;

import com.pragma.plazoleta.application.mapper.IOrderDetailResponseMapper;
import com.pragma.plazoleta.application.mapper.IOrderRequestMapper;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.exception.InvalidOrderStateException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderReadyHandlerTest {

    @Mock
    private IOrderServicePort orderServicePort;

    @Mock
    private IOrderRequestMapper requestMapper;

    @Mock
    private IOrderDetailResponseMapper detailMapper;

    @InjectMocks
    private OrderHandler handler;

    @Test
    void shouldDelegateReadyTransitionToServicePort() {

        handler.markOrderAsReady(12L, 91L);

        verify(orderServicePort)
                .markOrderAsReady(12L, 91L);

        verifyNoMoreInteractions(orderServicePort);

        verifyNoInteractions(requestMapper, detailMapper);
    }

    @Test
    void shouldPropagateOriginalDomainException() {

        var failure = new InvalidOrderStateException(
                "Order must be in preparation"
        );

        doThrow(failure)
                .when(orderServicePort)
                .markOrderAsReady(12L, 91L);

        assertSame(
                failure,
                assertThrows(
                        InvalidOrderStateException.class,
                        () -> handler.markOrderAsReady(12L, 91L)
                )
        );

        verify(orderServicePort)
                .markOrderAsReady(12L, 91L);

        verifyNoInteractions(requestMapper, detailMapper);
    }
}