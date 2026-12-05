package com.pragma.plazoleta.infrastructure.documentation;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfiguration {

    @Bean
    public OpenAPI customOpenApi(@Value(InfrastructureProperties.APP_DESCRIPTION) String appDescription,
                                 @Value(InfrastructureProperties.APP_VERSION) String appVersion) {
        return new OpenAPI().info(new Info()
                .title("Plazoleta API")
                .description(appDescription)
                .version(appVersion));
    }
}
