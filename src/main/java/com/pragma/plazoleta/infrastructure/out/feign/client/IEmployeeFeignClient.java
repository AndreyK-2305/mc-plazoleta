package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.pragma.plazoleta.infrastructure.out.feign.configuration.EmployeesFeignConfiguration;
import com.pragma.plazoleta.infrastructure.out.feign.configuration.UsersFeignConfiguration;
import com.pragma.plazoleta.infrastructure.out.feign.dto.InternalEmployeeActivationRequest;
import com.pragma.plazoleta.infrastructure.out.feign.dto.InternalEmployeeRequest;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

import java.util.UUID;

@FeignClient(name = "employees-service", url = "${services.users.url}",
        configuration = {UsersFeignConfiguration.class, EmployeesFeignConfiguration.class})
public interface IEmployeeFeignClient {

    @PostMapping(value = "/internal/employees", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<JsonNode> createDisabledEmployee(@RequestHeader("Idempotency-Key") UUID operationId,
                                                                @RequestBody InternalEmployeeRequest request);

    @PostMapping(value = "/internal/employees/{employeeId}/activate", consumes = MediaType.APPLICATION_JSON_VALUE)
    ResponseEntity<Void> activateEmployee(@PathVariable("employeeId") long employeeId,
                                          @RequestHeader("Idempotency-Key") UUID operationId,
                                          @RequestBody InternalEmployeeActivationRequest request);
}
