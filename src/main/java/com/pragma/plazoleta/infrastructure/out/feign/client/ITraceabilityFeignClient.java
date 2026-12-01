package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.out.feign.dto.TraceabilityEventRequestDto;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(
        name = "traceability-service",
        url = "${services.traceability.url}"
)
public interface ITraceabilityFeignClient {

    @PostMapping(
            path = "/internal/traceability/events",
            consumes = MediaType.APPLICATION_JSON_VALUE
    )
    ResponseEntity<Void> publishEvent(

            @RequestHeader("X-Service-Token")
            String serviceToken,

            @RequestBody
            TraceabilityEventRequestDto request
    );
}