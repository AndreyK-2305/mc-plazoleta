package com.pragma.plazoleta.infrastructure.out.feign.configuration;

import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class EmployeesFeignConfiguration {

    private static final String SERVICE_TOKEN_HEADER = "X-Service-Token";

    @Bean
    RequestInterceptor employeeServiceCredential(@Value("${services.users.internal-token}") String serviceToken) {
        return template -> {
            if (serviceToken.isBlank()) {
                throw new UserServiceResponseException("Internal employee credential is not configured");
            }
            template.removeHeader(SERVICE_TOKEN_HEADER);
            template.header(SERVICE_TOKEN_HEADER, serviceToken);
        };
    }
}
