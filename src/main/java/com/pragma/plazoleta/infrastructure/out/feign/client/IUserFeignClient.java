package com.pragma.plazoleta.infrastructure.out.feign.client;

import com.pragma.plazoleta.infrastructure.out.feign.configuration.UsersFeignConfiguration;
import com.pragma.plazoleta.infrastructure.out.feign.dto.UserRoleResponseDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(
        name = "users-service",
        url = "${services.users.url}",
        configuration = UsersFeignConfiguration.class
)
public interface IUserFeignClient {

    @GetMapping("/users/{id}/role")
    UserRoleResponseDto getUserRole(@PathVariable("id") Long userId);
}
