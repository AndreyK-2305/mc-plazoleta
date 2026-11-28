package com.pragma.plazoleta.infrastructure.input.rest;

import com.pragma.plazoleta.infrastructure.configuration.CategoryInitializer;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.DishEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.entity.RestaurantEntity;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.ICategoryRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IDishRepository;
import com.pragma.plazoleta.infrastructure.out.jpa.repository.IRestaurantRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.testcontainers.containers.MySQLContainer;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "services.users.url=http://127.0.0.1:1"
})
@AutoConfigureMockMvc
class DishCreationIntegrationTest {

    private static final long UNKNOWN_ID = Long.MAX_VALUE;
    private static final long CLIENT_SUPPLIED_ID = 100_000L;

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
    private CategoryInitializer categoryInitializer;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private long restaurantId;
    private long categoryId;

    @BeforeEach
    void prepareFixtures() {
        dishRepository.deleteAllInBatch();
        restaurantRepository.deleteAllInBatch();
        RestaurantEntity restaurant = restaurantRepository.saveAndFlush(new RestaurantEntity(
                null, "Test Restaurant", "000123456", "Main Street", "+573000000000",
                "https://example.com/logo.png", 1L));
        restaurantId = restaurant.getId();
        categoryId = jdbcTemplate.queryForObject(
                "SELECT id FROM categories WHERE name = 'FAST_FOOD'", Long.class);
    }

    @Test
    void shouldPersistAllFieldsWithExistingReferencesAndServerControlledState() throws Exception {
        long categoryCount = categoryRepository.count();

        submit("15000", restaurantId, categoryId)
                .andExpect(status().isCreated())
                .andExpect(content().string(""));

        assertEquals(1L, dishRepository.count());
        DishEntity dish = dishRepository.findAll().getFirst();
        assertNotNull(dish.getId());
        assertNotEquals(CLIENT_SUPPLIED_ID, dish.getId());
        assertEquals("Hamburger", dish.getName());
        assertEquals(15000, dish.getPrice());
        assertEquals("Classic hamburger", dish.getDescription());
        assertEquals("https://example.com/hamburger.png", dish.getImageUrl());
        assertTrue(dish.isActive());
        assertEquals(restaurantId, jdbcTemplate.queryForObject(
                "SELECT restaurant_id FROM dishes WHERE id = ?", Long.class, dish.getId()));
        assertEquals(categoryId, jdbcTemplate.queryForObject(
                "SELECT category_id FROM dishes WHERE id = ?", Long.class, dish.getId()));
        assertEquals(1L, restaurantRepository.count());
        assertEquals(categoryCount, categoryRepository.count());
    }

    @ParameterizedTest
    @CsvSource({"true, Restaurant not found", "false, Category not found"})
    void shouldRejectMissingReferencesWithoutInsertingDish(boolean missingRestaurant, String message) throws Exception {
        submit("15000", missingRestaurant ? UNKNOWN_ID : restaurantId, missingRestaurant ? categoryId : UNKNOWN_ID)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(message));

        assertEquals(0L, dishRepository.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {"null", "0", "-1", "15000.9", "\"15000\""})
    void shouldRejectInvalidPricesWithoutInsertingDish(String priceJson) throws Exception {
        submit(priceJson, restaurantId, categoryId).andExpect(status().isBadRequest());

        assertEquals(0L, dishRepository.count());
    }

    @Test
    void shouldCreateRequiredColumnsWithExpectedTypes() {
        assertEquals(Map.of(
                "id", "bigint",
                "name", "varchar(255)",
                "price", "int",
                "description", "varchar(1000)",
                "image_url", "varchar(2048)",
                "restaurant_id", "bigint",
                "category_id", "bigint",
                "active", "bit(1)"
        ), columnTypes("dishes"));
        assertEquals(Map.of(
                "id", "bigint",
                "name", "varchar(255)",
                "description", "varchar(1000)"
        ), columnTypes("categories"));
    }

    @Test
    void shouldDeclareForeignKeysToExistingParentTables() {
        Map<String, String> references = new HashMap<>();
        jdbcTemplate.query("""
                SELECT COLUMN_NAME, REFERENCED_TABLE_NAME, REFERENCED_COLUMN_NAME
                FROM information_schema.KEY_COLUMN_USAGE
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'dishes'
                  AND REFERENCED_TABLE_NAME IS NOT NULL
                """, row -> {
            references.put(row.getString("COLUMN_NAME"),
                    row.getString("REFERENCED_TABLE_NAME") + "." + row.getString("REFERENCED_COLUMN_NAME"));
        });

        assertEquals(Map.of("restaurant_id", "restaurants.id", "category_id", "categories.id"), references);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void shouldRejectDirectInsertWithMissingForeignKey(boolean missingRestaurant) {
        DataIntegrityViolationException failure = assertThrows(DataIntegrityViolationException.class,
                () -> jdbcTemplate.update("""
                        INSERT INTO dishes (name, price, description, image_url, restaurant_id, category_id, active)
                        VALUES ('Hamburger', 15000, 'Classic hamburger', 'https://example.com/hamburger.png', ?, ?, TRUE)
                        """, missingRestaurant ? UNKNOWN_ID : restaurantId, missingRestaurant ? categoryId : UNKNOWN_ID));

        assertEquals(1452, assertInstanceOf(SQLException.class, failure.getMostSpecificCause()).getErrorCode());
        assertEquals(0L, dishRepository.count());
    }

    @Test
    void shouldKeepParentsWhenDeletingDish() throws Exception {
        submit("15000", restaurantId, categoryId).andExpect(status().isCreated());
        dishRepository.deleteById(dishRepository.findAll().getFirst().getId());

        assertEquals(0L, dishRepository.count());
        assertTrue(restaurantRepository.existsById(restaurantId));
        assertTrue(categoryRepository.existsById(categoryId));
    }

    @Test
    void shouldSeedCatalogAtStartupAndLeaveItUnchangedOnRepeatedInitialization() {
        List<Map<String, Object>> seeded = categoryRows();
        assertEquals(List.of("DESSERTS", "DRINKS", "FAST_FOOD", "MAIN_COURSE", "STARTERS"),
                seeded.stream().map(row -> row.get("name")).toList());

        categoryInitializer.run();
        categoryInitializer.run();

        assertEquals(seeded, categoryRows());
    }

    @Test
    void shouldPublishDishCreationAndIntegerPriceInOpenApi() throws Exception {
        String responses = "$.paths['/dishes'].post.responses";
        String properties = "$.components.schemas.DishRequestDto.properties";
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath(responses + "['201']").exists())
                .andExpect(jsonPath(responses + "['400']").exists())
                .andExpect(jsonPath(responses + "['404']").exists())
                .andExpect(jsonPath(properties + ".price.type").value("integer"))
                .andExpect(jsonPath(properties + ".name.maxLength").value(255))
                .andExpect(jsonPath(properties + ".description.maxLength").value(1000))
                .andExpect(jsonPath(properties + ".imageUrl.maxLength").value(2048))
                .andExpect(jsonPath(properties + ".id").doesNotExist())
                .andExpect(jsonPath(properties + ".active").doesNotExist());
    }

    private List<Map<String, Object>> categoryRows() {
        return jdbcTemplate.queryForList("SELECT id, name, description FROM categories ORDER BY name");
    }

    private Map<String, String> columnTypes(String table) {
        Map<String, String> types = new HashMap<>();
        jdbcTemplate.query("""
                SELECT COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE
                FROM information_schema.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ?
                """, row -> {
            String name = row.getString("COLUMN_NAME");
            assertEquals("NO", row.getString("IS_NULLABLE"), name);
            types.put(name, row.getString("COLUMN_TYPE"));
        }, table);
        return types;
    }

    private ResultActions submit(String priceJson, long restaurantId, long categoryId) throws Exception {
        return mockMvc.perform(post("/dishes").contentType(MediaType.APPLICATION_JSON).content("""
                {
                    "id": %d,
                    "name": "Hamburger",
                    "price": %s,
                    "description": "Classic hamburger",
                    "imageUrl": "https://example.com/hamburger.png",
                    "restaurantId": %d,
                    "categoryId": %d,
                    "active": false
                }
                """.formatted(CLIENT_SUPPLIED_ID, priceJson, restaurantId, categoryId)));
    }
}
