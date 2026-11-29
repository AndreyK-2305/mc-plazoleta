package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import com.pragma.plazoleta.support.TestJwt;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import org.testcontainers.containers.MySQLContainer;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "services.users.url=http://127.0.0.1:1"
})
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
@ContextConfiguration(initializers = TestJwt.Initializer.class)
class DishListingIntegrationTest {

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlTestConfiguration {

        @Bean
        @ServiceConnection
        MySQLContainer<?> mysql() {
            return new MySQLContainer<>("mysql:8.4");
        }
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IDishRepository dishRepository;

    @Autowired
    private IRestaurantRepository restaurantRepository;

    @Autowired
    private ICategoryRepository categoryRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long restaurantId;
    private long otherRestaurantId;

    private long foodCategoryId;
    private long drinksCategoryId;

    private long hamburgerId;
    private long hotDogId;
    private long sodaId;

    @BeforeEach
    void prepareFixtures() {

        dishRepository.deleteAllInBatch();
        restaurantRepository.deleteAllInBatch();

        restaurantId = createRestaurant("Restaurant One", "10001");

        otherRestaurantId = createRestaurant(
                "Restaurant Two", "10002"
        );

        foodCategoryId = jdbcTemplate.queryForObject(
                "SELECT id FROM categories WHERE name = 'FAST_FOOD'",
                Long.class
        );

        drinksCategoryId = jdbcTemplate.queryForObject(
                "SELECT id FROM categories WHERE name = 'DRINKS'",
                Long.class
        );

        hamburgerId = createDish(
                "Hamburger", restaurantId, foodCategoryId, true
        );

        createDish(
                "Inactive pizza", restaurantId, foodCategoryId, false
        );

        hotDogId = createDish(
                "Hot Dog", restaurantId, foodCategoryId, true
        );

        createDish(
                "Foreign dish", otherRestaurantId, foodCategoryId, true
        );

        sodaId = createDish(
                "Soda", restaurantId, drinksCategoryId, true
        );
    }

    @Test
    void shouldListOnlyActiveDishesFromRequestedRestaurant()
            throws Exception {

        listDishes(restaurantId, null, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[0].id").value(hamburgerId))
                .andExpect(jsonPath("$.content[1].id").value(hotDogId))
                .andExpect(jsonPath("$.content[2].id").value(sodaId))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1))
                .andExpect(jsonPath("$.content[0].active").doesNotExist())
                .andExpect(jsonPath("$.content[0].restaurantId").doesNotExist());
    }

    @Test
    void shouldFilterDishesByCategory() throws Exception {

        listDishes(restaurantId, foodCategoryId, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(hamburgerId))
                .andExpect(jsonPath("$.content[1].id").value(hotDogId))
                .andExpect(jsonPath("$.totalElements").value(2));
    }

    @Test
    void shouldListDishesFromAnotherCategory() throws Exception {

        listDishes(restaurantId, drinksCategoryId, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(sodaId))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void shouldPaginateFilteredResults() throws Exception {

        listDishes(restaurantId, foodCategoryId, 0, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(hamburgerId))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(1))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.totalPages").value(2));

        listDishes(restaurantId, foodCategoryId, 1, 1)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(hotDogId))
                .andExpect(jsonPath("$.page").value(1));
    }

    @Test
    void shouldReturnEmptyPageOutsideAvailableRange()
            throws Exception {

        listDishes(restaurantId, null, 10, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    void shouldReturnEmptyPageWhenRestaurantHasNoDishes()
            throws Exception {

        long emptyRestaurantId =
                createRestaurant("Empty Restaurant", "10003");

        listDishes(emptyRestaurantId, null, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    void shouldReturnEmptyPageWhenCategoryHasNoMatches()
            throws Exception {

        listDishes(otherRestaurantId, drinksCategoryId, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void shouldUseDefaultPagination() throws Exception {

        mockMvc.perform(
                        get("/restaurants/{id}/dishes", restaurantId)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwt.token("CUSTOMER", 1L)
                                )
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.totalElements").value(3));
    }

    @ParameterizedTest
    @CsvSource({
            "-1,10",
            "0,0",
            "0,-1",
            "0,101"
    })
    void shouldRejectInvalidPagination(int page, int size)
            throws Exception {

        listDishes(restaurantId, null, page, size)
                .andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @CsvSource({
            "page,abc",
            "size,abc",
            "categoryId,abc"
    })
    void shouldRejectNonNumericParameters(String parameter, String value)
            throws Exception {

        mockMvc.perform(
                        get("/restaurants/{id}/dishes", restaurantId)
                                .param(parameter, value)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwt.token("CUSTOMER", 1L)
                                )
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void shouldReturnNotFoundForMissingRestaurant()
            throws Exception {

        listDishes(Long.MAX_VALUE, null, 0, 10)
                .andExpect(status().isNotFound());
    }

    @Test
    void shouldReturnNotFoundForMissingCategory()
            throws Exception {

        listDishes(restaurantId, Long.MAX_VALUE, 0, 10)
                .andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @CsvSource({
            "ADMIN,403",
            "OWNER,403",
            "EMPLOYEE,403",
            "ANONYMOUS,401",
            "INVALID,401"
    })
    void shouldRejectUnauthorizedRequests(String role, int expected)
            throws Exception {

        var request = get("/restaurants/{id}/dishes", restaurantId);

        if (!"ANONYMOUS".equals(role)) {

            String token = "INVALID".equals(role)
                    ? TestJwt.wrongKey()
                    : TestJwt.token(role, 1L);

            request.header("Authorization", "Bearer " + token);
        }

        mockMvc.perform(request)
                .andExpect(status().is(expected));
    }

    @Test
    void shouldExcludeDishAfterOwnerDisablesIt()
            throws Exception {

        mockMvc.perform(
                        patch("/dishes/{id}/status", hamburgerId)
                                .header(
                                        "Authorization",
                                        "Bearer " + TestJwt.token("OWNER", 1L)
                                )
                                .contentType("application/json")
                                .content("""
                                        {"active": false}
                                        """)
                )
                .andExpect(status().isNoContent());

        listDishes(restaurantId, foodCategoryId, 0, 10)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(hotDogId))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    private ResultActions listDishes(
            long restaurantId,
            Long categoryId,
            int page,
            int size
    ) throws Exception {

        var request = get("/restaurants/{id}/dishes", restaurantId)
                .param("page", String.valueOf(page))
                .param("size", String.valueOf(size))
                .header(
                        "Authorization",
                        "Bearer " + TestJwt.token("CUSTOMER", 1L)
                );

        if (categoryId != null) {
            request.param("categoryId", String.valueOf(categoryId));
        }

        return mockMvc.perform(request);
    }

    private long createRestaurant(String name, String nit) {

        RestaurantEntity restaurant = new RestaurantEntity(
                null,
                name,
                nit,
                "Main Street",
                "+573000000000",
                "https://example.com/logo.png",
                1L
        );

        return restaurantRepository.saveAndFlush(restaurant).getId();
    }

    private long createDish(
            String name,
            long restaurantId,
            long categoryId,
            boolean active
    ) {

        DishEntity dish = new DishEntity(
                null,
                name,
                15000,
                "Test description",
                "https://example.com/dish.png",
                restaurantRepository.findById(restaurantId).orElseThrow(),
                categoryRepository.findById(categoryId).orElseThrow(),
                active
        );

        return dishRepository.saveAndFlush(dish).getId();
    }
}