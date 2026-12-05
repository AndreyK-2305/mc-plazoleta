package com.pragma.plazoleta.infrastructure.configuration;

import com.pragma.plazoleta.infrastructure.constants.InfrastructureProperties;
import com.pragma.plazoleta.domain.api.IDishServicePort;
import com.pragma.plazoleta.domain.api.IEmployeeServicePort;
import com.pragma.plazoleta.domain.api.IOrderServicePort;
import com.pragma.plazoleta.domain.spi.IEmployeeProvisioningPort;
import com.pragma.plazoleta.domain.spi.IOrderPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantEmployeePersistencePort;
import com.pragma.plazoleta.domain.usecase.EmployeeUseCase;
import com.pragma.plazoleta.domain.usecase.OrderUseCase;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.EmployeeServiceClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.client.IEmployeeFeignClient;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.RestaurantEmployeeJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEmployeeEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantEmployeeRepository;
import com.pragma.plazoleta.domain.api.IRestaurantServicePort;
import com.pragma.plazoleta.domain.spi.ICategoryPersistencePort;
import com.pragma.plazoleta.domain.spi.IDishPersistencePort;
import com.pragma.plazoleta.domain.spi.IRestaurantPersistencePort;
import com.pragma.plazoleta.domain.spi.IUserServiceClientPort;
import com.pragma.plazoleta.domain.usecase.DishUseCase;
import com.pragma.plazoleta.domain.usecase.RestaurantUseCase;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.UserServiceClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserFeignClient;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.CategoryJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.DishJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.OrderJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.adapter.RestaurantJpaAdapter;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IDishEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IOrderEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.mapper.IRestaurantEntityMapper;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IOrderRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import com.pragma.plazoleta.domain.spi.IDeliveryPinPort;
import jakarta.persistence.EntityManager;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import com.pragma.plazoleta.domain.spi.ICustomerContactPort;
import com.pragma.plazoleta.domain.spi.IMessagingServicePort;
import com.pragma.plazoleta.domain.spi.IUserEmailPort;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.UserEmailClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.client.IUserEmailFeignClient;
import com.pragma.plazoleta.domain.spi.ITraceabilityServicePort;
import com.pragma.plazoleta.domain.spi.ITraceabilityOutboxPort;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.TraceabilityServiceClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.client.ITraceabilityFeignClient;

import com.pragma.plazoleta.infrastructure.out.feign.client.ICustomerContactFeignClient;
import com.pragma.plazoleta.infrastructure.out.feign.client.IMessagingFeignClient;

import com.pragma.plazoleta.infrastructure.out.feign.adapter.CustomerContactClientAdapter;
import com.pragma.plazoleta.infrastructure.out.feign.adapter.MessagingServiceClientAdapter;

import org.springframework.beans.factory.annotation.Value;

import java.time.Clock;

@Configuration
@EnableFeignClients(clients = {
        IUserFeignClient.class,
        IEmployeeFeignClient.class,
        ICustomerContactFeignClient.class,
        IMessagingFeignClient.class,
        IUserEmailFeignClient.class,
        ITraceabilityFeignClient.class
})
public class BeanConfiguration {

    @Bean
    public Clock orderClock() {
        return Clock.systemUTC();
    }

    @Bean
    public OrderJpaAdapter orderPersistencePort(IOrderRepository orders, IRestaurantRepository restaurants,
                                                IDishRepository dishes, IOrderEntityMapper mapper,
                                                EntityManager entityManager) {
        return new OrderJpaAdapter(orders, restaurants, dishes, mapper, entityManager);
    }

    @Bean
    public IEmployeeProvisioningPort employeeProvisioningPort(IEmployeeFeignClient employeeFeignClient) {
        return new EmployeeServiceClientAdapter(employeeFeignClient);
    }

    @Bean
    public IRestaurantEmployeePersistencePort restaurantEmployeePersistencePort(
            IRestaurantEmployeeRepository repository, IRestaurantEmployeeEntityMapper mapper) {
        return new RestaurantEmployeeJpaAdapter(repository, mapper);
    }

    @Bean
    public IEmployeeServicePort employeeServicePort(IRestaurantPersistencePort restaurants,
                                                     IEmployeeProvisioningPort users,
                                                     IRestaurantEmployeePersistencePort associations) {
        return new EmployeeUseCase(restaurants, users, associations);
    }

    @Bean
    public IRestaurantPersistencePort restaurantPersistencePort(
            IRestaurantRepository restaurantRepository,
            IRestaurantEntityMapper restaurantEntityMapper
    ) {
        return new RestaurantJpaAdapter(restaurantRepository, restaurantEntityMapper);
    }

    @Bean
    public IUserServiceClientPort userServiceClientPort(IUserFeignClient userFeignClient) {
        return new UserServiceClientAdapter(userFeignClient);
    }

    @Bean
    public IRestaurantServicePort restaurantServicePort(
            IRestaurantPersistencePort restaurantPersistencePort,
            IUserServiceClientPort userServiceClientPort
    ) {
        return new RestaurantUseCase(restaurantPersistencePort, userServiceClientPort);
    }

    @Bean
    public ICategoryPersistencePort categoryPersistencePort(
            ICategoryRepository categoryRepository
    ) {
        return new CategoryJpaAdapter(categoryRepository);
    }

    @Bean
    public IDishPersistencePort dishPersistencePort(
            IDishRepository dishRepository,
            IDishEntityMapper dishEntityMapper,
            IRestaurantRepository restaurantRepository,
            ICategoryRepository categoryRepository
    ) {
        return new DishJpaAdapter(
                dishRepository,
                dishEntityMapper,
                restaurantRepository,
                categoryRepository
        );
    }

    @Bean
    public IDishServicePort dishServicePort(
            ICategoryPersistencePort categoryPersistencePort,
            IDishPersistencePort dishPersistencePort,
            IRestaurantPersistencePort restaurantPersistencePort
    ) {
        return new DishUseCase(
                categoryPersistencePort,
                dishPersistencePort,
                restaurantPersistencePort
        );
    }

    @Bean
    public IOrderServicePort orderServicePort(
            IOrderPersistencePort orders,
            IRestaurantPersistencePort restaurants,
            IDishPersistencePort dishes,
            IRestaurantEmployeePersistencePort employees,
            Clock orderClock,
            IDeliveryPinPort deliveryPinPort,
            ITraceabilityOutboxPort traceabilityOutbox
    ) {

        return new TransactionalOrderService(
                new OrderUseCase(
                        orders,
                        restaurants,
                        dishes,
                        employees,
                        orderClock,
                        deliveryPinPort,
                        traceabilityOutbox
                )
        );
    }

    @Bean
    public ICustomerContactPort customerContactPort(

            ICustomerContactFeignClient client,

            @Value(InfrastructureProperties.SERVICES_USERS_CUSTOMER_CONTACT_TOKEN)
            String serviceToken
    ) {

        return new CustomerContactClientAdapter(
                client,
                serviceToken
        );
    }

    @Bean
    public IMessagingServicePort messagingServicePort(

            IMessagingFeignClient client,

            @Value(InfrastructureProperties.SERVICES_MESSAGING_INTERNAL_TOKEN)
            String serviceToken
    ) {

        return new MessagingServiceClientAdapter(
                client,
                serviceToken
        );
    }

    @Bean
    public IUserEmailPort userEmailPort(

            IUserEmailFeignClient client,

            @Value(InfrastructureProperties.SERVICES_USERS_USER_EMAIL_TOKEN_OPTIONAL)
            String serviceToken
    ) {

        return new UserEmailClientAdapter(
                client,
                serviceToken
        );
    }

    @Bean
    public ITraceabilityServicePort traceabilityServicePort(

            ITraceabilityFeignClient client,

            @Value(InfrastructureProperties.SERVICES_TRACEABILITY_INTERNAL_TOKEN_OPTIONAL)
            String serviceToken
    ) {

        return new TraceabilityServiceClientAdapter(
                client,
                serviceToken
        );
    }
}
