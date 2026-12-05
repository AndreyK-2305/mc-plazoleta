package com.pragma.plazoleta.infrastructure.out.feign.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.infrastructure.constants.HttpConstants;
import com.pragma.plazoleta.infrastructure.exception.UserServiceResponseException;
import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

public class EmployeesFeignConfiguration {

    @Bean
    RequestInterceptor employeeServiceCredential(@Value(InfrastructureProperties.SERVICES_USERS_INTERNAL_TOKEN) String serviceToken) {
        return template -> {
            if (serviceToken.isBlank()) {
                throw new UserServiceResponseException("Internal employee credential is not configured");
            }
            template.removeHeader(HttpConstants.SERVICE_TOKEN_HEADER);
            template.header(HttpConstants.SERVICE_TOKEN_HEADER, serviceToken);
        };
    }
}
